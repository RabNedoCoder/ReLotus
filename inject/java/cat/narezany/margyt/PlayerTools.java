package cat.narezany.margyt;
import android.content.Context;import java.lang.ref.WeakReference;
/** Native player manager operations; preserve normal playback and configure only hold acceleration. */
public final class PlayerTools {
 static final String SPEED="player_default_speed",STEP="player_seek_step",REVERSE="player_reverse_rate";
 private static WeakReference<Object> current=new WeakReference<Object>(null);
 private static String aid="";private static WeakReference<Object> post=new WeakReference<Object>(null);private static Runnable rewind;private static final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 static float speed(){try{float v=AccountAppearance.prefs(Margy.context()).getFloat(SPEED,2f);return validSpeed(v)?v:2f;}catch(Throwable ignored){return 2f;}}
 static boolean validSpeed(float v){return !Float.isNaN(v)&&!Float.isInfinite(v)&&v>=.5f&&v<=3f;}
 static int step(){try{return Math.max(1,Math.min(60,AccountAppearance.prefs(Margy.context()).getInt(STEP,10)));}catch(Throwable ignored){return 10;}}
 static float reverse(){try{float v=AccountAppearance.prefs(Margy.context()).getFloat(REVERSE,1f);return validSpeed(v)?v:1f;}catch(Throwable ignored){return 1f;}}
 public static void resumed(Object controller,String eventAid){
  try{
   Object playing=NativeRead.get(controller,"LLJJJIL");String next=NativeRead.aid(playing);if(next.length()==0 || eventAid==null || !next.equals(eventAid))return;
   post=new WeakReference<Object>(playing);
   Object manager=NativeRead.get(controller,"getPlayerManager");if(manager==null)return;
   current=new WeakReference<Object>(manager);
   if(next.equals(aid)){SponsorBlock.playing(next);return;}
   aid=next;cancelSmooth();
   VideoStats.report(playing);
   SponsorBlock.playing(next);
  }catch(Throwable error){Diary.note("default speed: "+error);}
 }
 static void accountChanged(){aid="";current=new WeakReference<Object>(null);post=new WeakReference<Object>(null);cancelSmooth();}
 public static void heard(Object controller,String eventAid){
  if(eventAid==null||eventAid.length()==0)return;
  if(android.os.Looper.myLooper()!=android.os.Looper.getMainLooper()){handler.post(()->heard(controller,eventAid));return;}
  if(eventAid.equals(aid)&&current.get()!=null){SponsorBlock.playing(eventAid);return;}
  resumed(controller,eventAid);
 }
 static Object manager(){return current.get();}
 static String aid(){return aid;}
 static Object post(){return post.get();}
 static long position(Object manager){return NativeRead.number(NativeRead.get(manager,"getCurrentPosition"));}
 static long duration(Object manager){return NativeRead.number(NativeRead.get(manager,"getDuration"));}
 static void seekTo(Object manager,long position,long duration){if(manager!=null&&duration>0)seekAt(manager,Math.max(0,Math.min(duration-1,position)),duration);}
 static void setSpeed(float value){
  if(!validSpeed(value)){Screen.say(Text.SPEED_RANGE);return;}
  cancelSmooth();AccountAppearance.prefs(Margy.context()).edit().putFloat(SPEED,value).apply();
 }
 static boolean applyHoldRate(){Object manager=current.get();if(manager==null)return false;try{NativeRead.floating(manager,"LJJIJL",speed());return true;}catch(Throwable error){Diary.note("hold speed: "+error);return false;}}
 static void choose(Context c){choose(c,null);}
 static void choose(Context c,Runnable changed){
  new ModDialog.Builder(c).setItems(new String[]{"1×","1.5×","2×",Text.CUSTOM_SPEED},(dialog,index)->{
   if(index<3){setSpeed(new float[]{1f,1.5f,2f}[index]);if(changed!=null)changed.run();return;}
   Panel p=Panel.with(c,Skin.remembered(c),Text.PLAYER_SPEED);android.widget.EditText input=p.field("0.5–3×");input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);input.setText(Float.toString(speed()));
   p.primaryKeepOpen(Text.APPLY,()->{try{float v=Float.parseFloat(input.getText().toString().replace(',','.'));if(!validSpeed(v)){Screen.say(Text.SPEED_RANGE);return;}setSpeed(v);p.close();if(changed!=null)changed.run();}catch(Throwable ignored){Screen.say(Text.SPEED_RANGE);}});p.quiet(Text.CLOSE,null);p.show();
  }).show();
 }
 static void seek(boolean forward,boolean smooth){
  final Object manager=current.get();if(manager==null){Screen.say(Text.PLAYER_NOT_READY);return;}
  final long duration=NativeRead.number(NativeRead.get(manager,"getDuration")),position=NativeRead.number(NativeRead.get(manager,"getCurrentPosition"));
  if(duration<=0 || position<0){Screen.say(Text.PLAYER_NOT_READY);return;}
  final long target=Math.max(0,Math.min(duration-1,position+(forward?1:-1)*step()*1000L));cancelSmooth();
  if(!smooth){seekAt(manager,target,duration);return;}
  final String video=aid;final long began=android.os.SystemClock.uptimeMillis();final long length=Math.max(1,(long)(Math.abs(target-position)/reverse()));
  Runnable task=new Runnable(){public void run(){
   if(rewind!=this)return;
   if(!video.equals(aid)||current.get()!=manager){cancelSmooth();return;}
   long elapsed=Math.max(0,android.os.SystemClock.uptimeMillis()-began);double progress=Math.min(1d,(double)elapsed/length);
   seekAt(manager,position+(long)((target-position)*progress),duration);
   if(rewind!=this)return;if(progress>=1d)rewind=null;else handler.postDelayed(this,140L);
  }};rewind=task;handler.post(task);
 }

 /** 0 to 1: how far the current video has played, or -1 when the player is not known yet. */
 static float progress(){Object manager=current.get();if(manager==null)return -1f;try{long duration=NativeRead.number(NativeRead.get(manager,"getDuration")),position=NativeRead.number(NativeRead.get(manager,"getCurrentPosition"));if(duration<=0||position<0)return -1f;return Math.max(0f,Math.min(1f,(float)position/duration));}catch(Throwable error){return -1f;}}
 /** 1 when playing, 0 when paused, -1 when player state is unknown. */
 static int playingState(){Object manager=current.get();if(manager==null)return -1;try{Object v=NativeRead.get(manager,"isPlaying");if(v instanceof Boolean)return ((Boolean)v).booleanValue()?1:0;return -1;}catch(Throwable ignored){return -1;}}
 static long durationMs(){Object manager=current.get();if(manager==null)return -1L;try{long d=NativeRead.number(NativeRead.get(manager,"getDuration"));return d>0?d:-1L;}catch(Throwable ignored){return -1L;}}
 static float percent(long position,long duration){return duration<=0?0f:Math.max(0f,Math.min(100f,100f*position/duration));}
 private static void seekAt(Object manager,long position,long duration){try{NativeRead.floating(manager,"seek",percent(position,duration));}catch(Throwable error){cancelSmooth();Diary.note("seek: "+error);Screen.say(Text.PLAYER_NOT_READY);}}
 static void cancelSmooth(){Runnable active=rewind;rewind=null;if(active!=null)handler.removeCallbacks(active);}
}
