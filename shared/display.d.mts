export type DisplayMode='tv'|'mobile'|'desktop';
export const PHONE_SHORT_SIDE:number;
export function isTvAgent(agent:string):boolean;
export function savedTvByMistake(input:{agent:string;touch:boolean;shortSide:number;checked:boolean}):boolean;
export function displayMode(input:{tvMode:boolean;tvDevice:boolean;touch:boolean;shortSide:number}):DisplayMode;
export function keyboardOpen(input:{editing:boolean;height:number;fullHeight:number}):boolean;
