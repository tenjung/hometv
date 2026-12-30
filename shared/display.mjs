// One rule for every screen. Window width alone never decides, so rotating a phone keeps its menu.
export const PHONE_SHORT_SIDE=600;
// The app calls itself HomeTVApp on phones too, so its own name must not count as a TV.
export const isTvAgent=agent=>/Android.*(TV|BRAVIA|AFT|SHIELD)|GoogleTV|AndroidTV/i.test(agent.replace(/HomeTVApp/gi,''));
// Earlier versions saved TV mode on phones for that reason, without the family choosing it.
export const savedTvByMistake=({agent,touch,shortSide,checked})=>!checked&&/HomeTVApp/i.test(agent)&&displayMode({tvMode:false,tvDevice:isTvAgent(agent),touch,shortSide})==='mobile';
export function displayMode({tvMode,tvDevice,touch,shortSide}){
 if(tvMode)return 'tv';
 return !tvDevice&&touch&&shortSide<=PHONE_SHORT_SIDE?'mobile':'desktop';
}
// A focused field alone is not enough: Android can hide the keyboard and keep the focus.
export const keyboardOpen=({editing,height,fullHeight})=>editing&&fullHeight-height>120;
