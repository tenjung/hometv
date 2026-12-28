import type {Channel} from '../src/types';
export function watchable(c:Channel):boolean;
export function viewingCatalog<T extends Channel>(channels:T[]):T[];
export function menuGroup(c:Channel):'radio'|'external'|'tv'|'home';
export const mainMenus:['home'|'tv'|'radio'|'external'|'favorites',string][];
