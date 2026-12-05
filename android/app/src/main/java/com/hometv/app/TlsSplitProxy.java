package com.hometv.app;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.Future;
import java.util.concurrent.ExecutionException;

/** Loopback-only CONNECT relay. Splits the first ClientHello record; never decrypts TLS.
 * This is a connectivity experiment, not an encrypted tunnel or DNS privacy feature.
 */
final class TlsSplitProxy implements AutoCloseable {
    private final ServerSocket listener;
    private final ExecutorService workers = Executors.newCachedThreadPool();
    private final Semaphore slots = new Semaphore(24);
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();

    TlsSplitProxy() throws IOException {
        listener = new ServerSocket();
        listener.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 24);
        Thread acceptor = new Thread(this::accept, "hometv-tls-split");
        acceptor.setDaemon(true);
        acceptor.start();
    }

    int port() { return listener.getLocalPort(); }

    private void accept() {
        while (!listener.isClosed()) {
            try {
                Socket client = listener.accept();
                if (!slots.tryAcquire()) { client.close(); continue; }
                sockets.add(client);
                try {
                    workers.execute(() -> {
                        try { relay(client); }
                        finally { release(client); slots.release(); }
                    });
                } catch (RejectedExecutionException stopped) {
                    release(client);
                    slots.release();
                }
            } catch (IOException failure) {
                // An unexpected listener failure must not leave an unserviced open port.
                close();
            }
        }
    }

    private void relay(Socket client) {
        Socket upstream = new Socket();
        sockets.add(upstream);
        boolean connected = false;
        try {
            client.setSoTimeout(15000);
            client.setTcpNoDelay(true);
            InputStream input = client.getInputStream();
            String header = readHeader(input);
            String[] request = header.substring(0, header.indexOf("\r\n")).split(" ");
            if (request.length != 3 || !"CONNECT".equals(request[0])
                    || !request[2].startsWith("HTTP/1.")) throw new IOException("CONNECT required");
            URI target;
            try { target = new URI("https://" + request[1]); }
            catch (Exception invalid) { throw new IOException("Invalid authority", invalid); }
            if (target.getHost() == null || target.getUserInfo() != null
                    || target.getRawQuery() != null || target.getRawFragment() != null
                    || !target.getRawPath().isEmpty() || target.getPort() < 1
                    || target.getPort() > 65535) throw new IOException("Invalid authority");
            upstream.connect(new InetSocketAddress(target.getHost(), target.getPort()), 10000);
            upstream.setTcpNoDelay(true);
            upstream.setSoTimeout(300000);
            OutputStream response = client.getOutputStream();
            response.write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            response.flush();
            connected = true;
            Future<?> download = workers.submit(() -> {
                try { copy(upstream.getInputStream(), client.getOutputStream()); client.shutdownOutput(); }
                catch (IOException failure) { release(client); release(upstream); }
            });
            splitFirstRecord(input, upstream.getOutputStream());
            client.setSoTimeout(300000);
            copy(input, upstream.getOutputStream());
            upstream.shutdownOutput();
            // Preserve responses after a client half-close, and retain the connection slot.
            download.get();
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException failure) {
            // Closing both sockets below propagates a failed downstream relay.
        } catch (IOException | RejectedExecutionException failure) {
            if (!connected) {
                try {
                    client.getOutputStream().write(("HTTP/1.1 502 Bad Gateway\r\n"
                            + "Connection: close\r\nContent-Length: 0\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                } catch (IOException disconnected) { /* Client has already disconnected. */ }
            }
        } finally {
            release(upstream);
        }
    }

    private static String readHeader(InputStream input) throws IOException {
        ByteArrayOutputStream header = new ByteArrayOutputStream();
        int tail = 0;
        while (header.size() < 8192) {
            int b = input.read();
            if (b < 0) throw new EOFException();
            header.write(b);
            tail = (tail << 8) | b;
            if (tail == 0x0d0a0d0a) return header.toString("US-ASCII");
        }
        throw new IOException("Proxy header too large");
    }

    static void splitFirstRecord(InputStream input, OutputStream output) throws IOException {
        byte[] header = readExactly(input, 5);
        int size = ((header[3] & 255) << 8) | (header[4] & 255);
        if (header[0] != 22 || header[1] != 3 || size < 1 || size > 16384)
            throw new IOException("Expected TLS handshake record");
        byte[] body = readExactly(input, size);
        if (body[0] != 1) throw new IOException("Expected ClientHello");
        // Small TLS records also split long SNI names across record boundaries.
        // TCP packet boundaries remain under the OS/network's control.
        for (int offset = 0; offset < size; offset += 32) {
            int length = Math.min(32, size - offset);
            output.write(new byte[]{22, header[1], header[2], 0, (byte) length});
            output.write(body, offset, length);
            output.flush();
        }
    }

    private static byte[] readExactly(InputStream input, int length) throws IOException {
        byte[] data = new byte[length];
        int offset = 0;
        while (offset < length) {
            int n = input.read(data, offset, length - offset);
            if (n < 0) throw new EOFException();
            offset += n;
        }
        return data;
    }

    private static void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[32768];
        int n;
        while ((n = input.read(buffer)) != -1) output.write(buffer, 0, n);
        output.flush();
    }

    private void release(Socket socket) {
        sockets.remove(socket);
        try { socket.close(); } catch (IOException closed) { /* Already closed. */ }
    }

    @Override public void close() {
        try { listener.close(); } catch (IOException closed) { /* Already closed. */ }
        for (Socket socket : sockets) release(socket);
        workers.shutdownNow();
    }
}
