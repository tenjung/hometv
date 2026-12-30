import type {Channel} from '../src/types';
export type AdminCategory='all'|'tv'|'radio'|'external'|'home';
export type AdminStatus='all'|'eligible'|'hidden'|'excluded';
export const adminCategories:[AdminCategory,string][];
export const adminStatuses:[AdminStatus,string][];
export function adminStatus(channel:Channel):Exclude<AdminStatus,'all'>;
export function adminCategoryCounts(channels:Channel[]):Record<AdminCategory,number>;
export function filterAdminChannels<T extends Channel>(channels:T[],filters?:{category?:AdminCategory;status?:AdminStatus;query?:string}):T[];
export function adminReturnId(previousIds:string[],anchorId:string,currentIds:string[]):string|null;
