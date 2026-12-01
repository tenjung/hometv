# 2026년 11월 27일 업무일지 3부: IPTV 재생 확인·보류

## 한 일
- **IPTV 재생 확인 · 보류 기능** (`worker/iptv.mjs`, `src/IptvManage.tsx`)
  - 관리 → IPTV 소스 줄의 방패 버튼: 채널을 40개씩(동시 10개, 채널당 7초) 확인. 서버 요청 시간(60초) 안에 끝나도록 화면이 나눠서 이어 호출한다.
  - 확인 방법: 리디렉션을 따라가며(내부망 주소 차단) 응답 첫 부분이 `#EXTM3U`/MPD 이거나 영상 형식이면 정상. 응답 없음·4xx/5xx·웹페이지(로그인·미리보기 페이지) 응답은 **보류**. 영상 데이터는 받지·중계하지 않는다.
  - 보류 채널은 가족 화면(`/api/iptv`)에서 빠진다. 보류 목록(일시정지 버튼)에서 이유·시각을 보고 직접 풀 수 있고, 직접 푼 채널은 다음 확인에서도 그대로 둔다. 다시 확인하면 살아난 채널은 자동 복귀.
  - API: `POST /api/admin/iptv/:id/check {offset}`, `GET/PUT /api/admin/iptv/:id/hold`. 상태는 `settings` 의 `iptv_hold_{소스ID}` 에 저장, 소스 삭제 시 함께 삭제.
- 사용자가 준 m3u 형식(`tvg-logo="…", TJB SBS` 처럼 쉼표 뒤 공백) 파싱 테스트 추가. 테스트 46개 통과, 빌드 확인.

- **iptv-org 대한민국 목록 기본 추가**: `https://iptv-org.github.io/iptv/countries/kr.m3u` 를 기본 IPTV 소스 v2로 등록(`DEFAULT_IPTV`). 기존 DB(v1까지 완료)도 다음 가족 목록 조회 때 한 번 추가되고, 삭제하면 다시 생기지 않는다. 작업 환경에서는 이 주소가 프록시에 막혀 실제 채널 수는 배포 서버에서 확인해야 한다.

- **운영 배포**: Vercel 프로덕션 `dpl_Bhv2gxuthQFDf5eULLhDrKxP42zK` (브랜치 `ccr-3121bc04-cquivh`, 커밋 `bbf4f37`) → https://hometv-kappa.vercel.app 에 연결, READY. Android 앱은 이 주소를 WebView로 열기 때문에 APK 새 릴리스 없이 적용된다. 이후 `main` 에 fast-forward 로 합쳤고(2026-11-28), 운영 배포는 `main` 기준으로 돌아갔다.

- **라디오 메뉴 분리** (`src/App.tsx`): 왼쪽 메뉴에 '라디오'(실시간 TV 아래) 추가. KBS·SBS 공식 라디오 8개를 실시간 TV에서 빼서 모으고, 분류는 전체/KBS/SBS. 홈에도 '라디오' 줄 추가, '지금 바로 LIVE' 줄에서는 라디오 제외. 실시간 TV 분류에서 '라디오' 버튼 제거.

- **IPTV 썸네일 B안** (`src/App.tsx` `artMark`, `src/styles.css`): 로고가 있는 채널은 같은 로고를 흐리게(blur 20px) 카드 전체에 깔아 채널 색으로 채우고, 원본 로고를 카드 높이 80%로 가운데에 둔다. 분류는 오른쪽 아래 작은 꼬리표. 로고를 못 불러오면 예전처럼 분류 글자만 보인다. A안(꽉 찬 커버)·C안(로고+편성) 시안과 비교 후 사용자 선택.

- **춘천 MBC 기본 채널** (`shared/seeds.mjs`, `CATALOG_VERSION` 4): 춘천MBC 자체 공개 스트림 `https://stream.chmbc.co.kr/TV/myStream/playlist.m3u8` 을 실시간 TV 2번째 카드(내부 HLS 재생, 카드 디자인 'MBC' 네이비 추가)로 등록. 기존 DB에도 한 번만 추가, 지우면 다시 생기지 않음. MBC 본사 온에어는 외부 출처 'Not Allow'라 계속 외부 연결. 작업 환경에서 이 스트림 주소가 프록시로 막혀 실제 재생(CORS 포함)은 배포 후 확인 필요.

- **SBS 60초 미리보기 → SBS 로그인 연결** (`src/lib.tsx` `isSbsLogin`, `src/App.tsx`): 미리보기 채널(SBS·funE·Sports·Golf·Life·24시간 TV 등)을 누르면 60초 미리보기 대신 SBS 공식 라이브 페이지(`sbs.co.kr/live/…`)를 연다. 안드로이드 앱(WebView)에서는 SBS에 한 번 로그인하면 유지되어 그 화면에서 전체 시청, 뒤로 버튼으로 집TV 복귀. 표시는 'SBS 로그인' 꼬리표와 '로그인 후 전체 시청'. 채널 띠에서 넘어갈 때도 같은 방식. SBS 계정·이용권 조건은 SBS를 따른다(로그인 정보를 집TV가 다루지 않음).

- **deuktv 재생 목록 기본 추가** (`worker/iptv.mjs` 기본 소스 v3): `https://flyingdeuk.github.io/kodi/deuktv.m3u` (64채널, 지역 MBC·SBS 계열·EBS·KTV 등 방송사 자체 스트림 위주). 이 중 `mytv.dothome.co.kr` 재송출 9개(KBS 1·2TV, KBS Drama·Joy, MBC Drama 등)는 소스별 `excludeHosts` 로 제외. iptv-org 대한민국은 v2로 이미 등록됨.
- **리모컨 뒤로가기 → 왼쪽 메뉴** (`src/App.tsx`): 오른쪽 목록에 초점이 들어가면 히스토리 한 칸(`#browse`)을 쌓고, 뒤로가기로 빠지면 왼쪽 메뉴의 현재 항목으로 초점 이동. 메뉴에서 한 번 더 뒤로 하면 앱 메뉴(기존 동작). 시청 화면에서는 뒤로 → 목록 → 메뉴 순서. 앱(APK) 수정 없이 웹만으로 동작.

- **앱 v1.6 (versionCode 7): 외부 사이트 영상 재생 중 바 자동 숨김** (`android/.../MainActivity.java`): 앱에서 소리가 나는 동안(`AudioManager.isMusicActive`, iframe 플레이어 포함) 리모컨 입력이 3초 없으면 위쪽 주소창·툴바·진행 막대와 커서 점을 숨긴다. 키를 누르면 커서만 다시 보이고, 맨 위로 올라가면 툴바가 나온다. 재생이 멈추거나 다른 페이지로 가면 원래대로. 집TV 시청 화면은 기존 방식(#watch) 그대로. 사이트 플레이어 자체의 조작 막대는 그 사이트가 정한다(대부분 입력이 없으면 스스로 숨음). **이 환경엔 Android SDK가 없어 빌드 못 함 → Windows PC에서 `powershell -File android\release.ps1 -Notes "..."` 로 빌드·릴리스 필요.** 소리 없는(음소거) 영상은 감지 안 됨.

- **앱 v1.6 추가: 자동 전체화면 + 전체화면 중 플레이어 막대 숨김**
  - 자동 전체화면 (`assets/autofs.js`): 외부 사이트에서 소리가 1~2초 이상 나면 페이지에서 가장 큰 영상(재생 중인 video 우선, 아니면 플레이어 iframe)을 화면 전체로 키우고 커서 모드로 바꾼다. 뒤로 = 원래 화면(같은 페이지에서는 다시 자동으로 하지 않음). 앱 메뉴 '영상 자동 전체화면: 켬/끔' (기본 켬, TV에서만).
  - 플레이어 막대 숨김 (`assets/hidebars.js`): 전체화면(사이트 전체화면·자동 전체화면)에서 재생 중 3초 입력이 없으면 사이트 플레이어의 조작 막대(Plyr·video.js·JW·ArtPlayer·DPlayer·YouTube·xgplayer 등 + 이름에 controls/controlbar/progress-bar 가 들어간 요소)를 투명하게 한다. 키를 누르면 바로 다시 보임. `androidx.webkit` 의 `addDocumentStartJavaScript` 로 모든 프레임에 넣고, 맨 위 프레임에서 postMessage 로 iframe 안까지 전달. (사용자 TV 사진: 전체화면에서도 사이트 재생 막대가 계속 보이던 문제)
  - 빌드 설정: `android.useAndroidX=true`, `androidx.webkit:webkit:1.12.1` 추가. Playwright로 iframe 막대 숨김·되돌림, iframe 전체화면 확대·복원 확인. 실제 TV·APK 빌드는 미확인.

- **v1.6 릴리스 전 점검·수정**
  1. 재생 감지: 기기 전체 소리(`isMusicActive`) 대신 프레임 도우미(`hidebars.js`)가 각 프레임의 *소리 나는 video* 재생·정지를 `HomeTVNative.media(frameId, on)` 으로 알린다 → 다른 앱 음악·음소거 광고에 반응하지 않음. 모든 프레임 주입이 안 되는 옛 WebView 만 `isMusicActive` 로 대신.
  2. 막대 숨김 선택자: 이름 기반(`controls` 등) 규칙은 video·iframe 을 품은 요소를 제외(`:not(:has(video))`) → video.js `vjs-controls-enabled`, Plyr `plyr--hide-controls` 같은 플레이어 틀이 통째로 투명해지던 문제 수정. 정확한 선택자 규칙과 분리해 `:has` 미지원 시에도 정확한 규칙은 동작.
  3. 폰 제외: 자동 숨김·자동 전체화면·막대 숨김은 TV에서만(폰은 터치가 입력으로 안 잡혀 숨긴 막대를 못 꺼냄).
  4. 첫 누름은 보이기만: 막대·커서가 숨은 상태의 첫 방향키·확인은 보이기만 하고 동작(일시정지·클릭)은 하지 않음(뗄 때 신호도 삼킴).
  5. 자동 전체화면 대상: 재생을 알린 iframe(부모로 postMessage 전달해 표시) → 이 문서의 소리 나는 video 순. 둘 다 없으면 아무것도 키우지 않음(광고·지도 확대 방지). 옛 WebView 는 화면 30% 이상인 가장 큰 영상·iframe.
  - Playwright(가짜 앱 연결)로 확인: 막대만 숨고 플레이어 틀·영상 유지, 재생 없으면 'none', 재생 iframe 표시·선택·확대, 정지 보고.

- **앱 v1.6: 광고 차단** (`AdBlock.java`, `assets/adhosts.txt`, `assets/adblock.js`, 기본 켬, 앱 메뉴 '광고 차단: 켬/끔')
  - 요청 차단: 외부 사이트의 이미지·스크립트·iframe 요청 중 광고·악성 도메인(및 하위 도메인)을 빈 응답(204)으로 막는다. 목록 = 기본 70여 개(국내 광고망 mobon·dable·tenping 등 포함) + StevenBlack/hosts(MIT, 약 8만 개)를 일주일마다 내려받아 앱 저장소에 보관. 집TV 화면은 제외.
  - 광고 페이지로 넘기기·팝언더 차단: 광고 도메인으로 화면을 넘기는 것, 클릭 때 뜨는 광고 새 창을 열지 않음('광고 페이지를 막았어요' 안내). 누르지 않았는데 마켓·다른 앱을 여는 intent 도 무시.
  - 광고 자리 가리기: adsbygoogle·GPT·Taboola·MGID 등 흔한 광고 칸을 CSS로 숨김(모든 프레임).
  - 한계: 사이트가 자기 도메인에 직접 올린 배너(도박 배너 등)는 도메인으로 구분이 안 돼 남을 수 있음. 영상 스트림 안에 들어간 광고는 제거하지 않음. 광고 차단 감지 사이트는 그 사이트 정책을 따름(우회하지 않음).
  - 확인: Java 단위 확인(목록 80,635개 읽기, 광고 도메인 차단·공식 방송/IPTV/유튜브 주소 통과). APK·TV 미확인.

- **앱 빌드·릴리스 GitHub Actions** (`.github/workflows/android-release.yml`, 수동 실행): JDK 17·Gradle 8.9·러너의 Android SDK로 `assembleRelease`. 저장소 비밀값 `HOMETV_KEYSTORE_B64`(서명 키 base64, 선택: `HOMETV_STORE_PASSWORD`·`HOMETV_KEY_ALIAS`·`HOMETV_KEY_PASSWORD`, 없으면 android/androiddebugkey/android)이 있으면 그 키로 서명해 `app-v<versionName>` 릴리스에 `HomeTV.apk` 업로드, 없으면 빌드 확인만. 2026-12-01 v1.6 빌드 확인 성공(run 46606638010). 서명 키는 Windows PC에만 있어 비밀값 등록은 사용자가 그 PC에서 한 번 해야 함.

- **앱 1.6 릴리스 완료 (2026-12-01, `app-v1.6`, HomeTV.apk 938,201바이트)**
  - 이 작업 환경은 GitHub 비밀값 API·릴리스 생성·Android SDK 다운로드가 막혀 있어 다음 경로로 진행: Actions(`android-release.yml`)로 빌드 → 서명 전 APK를 초안 릴리스(build-…)에 올림 → 세션에서 받아 **구글 드라이브 `AI스터디/홈tv/hometv-signing.keystore`** 로 APK v2 서명(직접 작성한 서명기, v1.5 APK를 같은 키로 다시 서명했을 때 콘텐츠 다이제스트 일치로 검증) → 서명본을 `release-apk` 브랜치에 커밋 → Actions(`android-publish.yml`)가 릴리스로 올리고 초안 삭제.
  - 서명 키 인증서 SHA-256 `CC:CA:9E:ED…59:D5` = v1.5 와 동일(업데이트 설치 가능). 키 비밀번호는 기본값(android/androiddebugkey). 키 사본은 세션에서 삭제했고 저장소·GitHub 에는 올리지 않음.
  - 다음 릴리스를 더 쉽게 하려면: 저장소 비밀값 `HOMETV_KEYSTORE_B64` 를 등록하면 `android-release.yml` 한 번으로 빌드·서명·릴리스가 끝난다(공개 저장소라 키를 입력값·파일로 올리면 안 됨).

- **앱 1.7: 똑똑한 광고 차단** (사용자: 1.6 광고 차단을 켜도 광고가 계속 뜸)
  - 국내 광고 차단 목록 **List-KR**(GPL-3.0, jsDelivr `@list-kr/filterslists` dist uBlockOrigin, 앱에 넣지 않고 일주일마다 내려받음)을 해석하는 엔진 `FilterList.java`: 요청 규칙(`||도메인^`, 경로·와일드카드·`^`, `/정규식/`, `@@` 예외, `$domain=`(정규식 포함)·`$third-party`), 화면 규칙(`##`, `도메인##`, `#@#` 예외, `#$#` CSS, `example.*` 엔티티). 스크립트 주입(`##+js`)·텍스트 선택자(`:has-text` 등)는 건너뜀. List-KR 원본 조합 기준: 도메인 348·패턴 1,184·예외 47·전체 숨김 155·사이트별 891개 사이트, 요청 1건 판단 약 0.03ms.
  - 페이지 쪽(`adblock.js`): 목록 CSS + 모양 기반 탐지 — 다른 사이트로 가는 링크의 배너 그림(가로/세로 비 2.5 이상, gif, 흔한 광고 크기), 도박 문구(카지노·토토·슬롯 등) 링크, 화면을 덮는 고정 광고 상자. 영상 플레이어를 품은 요소는 제외. MutationObserver 로 나중에 붙는 광고도 처리.
  - 새 창: 광고 목록뿐 아니라 **다른 사이트로 가는 새 창은 한 번 막고**(아무 데나 누르면 뜨는 광고 창), 10초 안에 다시 누르면 연다.
  - 릴리스: `app-v1.7` (HomeTV.apk 944,733바이트, 1.6과 같은 경로로 빌드·서명·게시, 같은 서명 키).
  - Vercel 미리보기 실패 알림(1.6·1.7 때): APK만 있는 `release-apk` 브랜치를 Vercel이 웹으로 빌드하려다 `npm ci` 실패. 그 브랜치에 `vercel.json` (`git.deploymentEnabled: false`)을 넣어 배포를 끔(이후 푸시에서 배포 안 생김 확인). 운영(main) 배포와는 무관.
  - 확인: Java로 List-KR 규칙 해석·차단(언론사 배너 경로, nooo*.tv 배너, 공식 방송 주소 통과), Playwright로 모양 탐지(배너·도박 링크·고정 광고는 숨김, 같은 사이트 링크·일반 썸네일·플레이어·메뉴는 유지).

## 판단·보류한 것
- 공중파·IPTV 30초 미리보기 제한 우회(로그인 우회 등)는 하지 않는다(유료·인증 보호조치 무력화).
- `mytv.dothome.co.kr` 의 KBS 재송출 링크, 중국 커뮤니티의 한국 IPTV 재송출 주소는 기본 목록에 넣지 않는다. KBS는 기존 공식 라이브 사용.
- 사용자 m3u의 춘천 MBC(`stream.chmbc.co.kr`, 방송사 자체 스트림)·TJB SBS(http)는 관리자가 직접 입력으로 넣어 쓸 수 있다. http 스트림은 PC 브라우저(https 페이지)에서 막힐 수 있고 안드로이드 앱에서는 재생될 수 있다.

## 남은 일
1. 배포 후 iptv-org 대한민국 소스가 생겼는지 확인하고 재생 확인 실행. 사용자 m3u도 넣고 재생 확인을 돌려 보류 결과 확인.
2. 합법 채널 확대: 지역 MBC·SBS 계열사 공개 스트림, 공식 유튜브 라이브(YTN·연합뉴스TV·KTV 등) 추가 검토.
3. 주기적 자동 재생 확인(예: 하루 한 번) 여부 결정.
