package cat.narezany.margyt;
// Ported from TT Extras 1.0.4 (dev.glasstt.extras) with its author's permission.


import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

/** Version-scoped adapters of real outbound entry points. No invented network API.
 * All unrelated operations delegate unchanged; disabling restores owned caches. */
final class GhostMode {
 interface Flags { boolean on(String key); }
 interface Notice { void log(String message); }
 private final ImEventGate transport;
 private final Flags flags;private final Notice notice;
 private final List<GhostReflect.Patch> patches=Collections.synchronizedList(new ArrayList<>());
 private final Map<String,String> status=new java.util.concurrent.ConcurrentHashMap<>();
 private final Map<String,AtomicInteger> blocked=new LinkedHashMap<>();
 private final Map<Object,Boolean> installed=Collections.synchronizedMap(new IdentityHashMap<>());
 private volatile boolean closed;private volatile Object activityDelegate;
 GhostMode(Flags f,Notice n){flags=f;notice=n;transport=new ImEventGate(this::enabled,this::hit,n);for(String k:new String[]{"online","stories","read","typing","profiles","views"})blocked.put(k,new AtomicInteger());}
 boolean enabled(String channel){return !closed&&flags.on("ghost")&&flags.on("ghost_"+channel);}
 private void hit(String key){blocked.get(key).incrementAndGet();}
 private interface Work{void run()throws Exception;}
 private void attempt(String key,Work work){try{work.run();status.put(key,"точка отправки подключена");}catch(Exception e){String s=e.getClass().getSimpleName()+": "+e.getMessage();if(!s.equals(status.put(key,s)))notice.log("Ghost "+key+": "+s);}}
 void bootstrap(){
  // Intercept the lazy initializer without constructing TikTok services before Application.onCreate.
  if(closed||!flags.on("ghost"))return;
  attempt("online",()->{
   Object cache=GhostReflect.stat("X.12Qu","LIZIZ");Field value=GhostReflect.field(cache.getClass(),"LLJJIII");
   synchronized(cache){Object current=value.get(cache);Object sentinel=GhostReflect.stat("X.0CPd","LIZ");
    if(current!=sentinel){activityDelegate=current;return;}
    Field initializer=GhostReflect.field(cache.getClass(),"LL");Object original=initializer.get(cache);
    Class<?> fn=GhostReflect.type("kotlin.jvm.functions.Function0");
    Object wrapper=Proxy.newProxyInstance(fn.getClassLoader(),new Class<?>[]{fn},(p,m,a)->{
     Object result=GhostReflect.invoke(m,original,a);if(!m.getName().equals("invoke")||closed)return result;
     activityDelegate=result;Class<?> service=GhostReflect.type("com.ss.android.ugc.aweme.im.activity.status.sdk.api.ActivityStatusService");
     Object adapter=Proxy.newProxyInstance(service.getClassLoader(),new Class<?>[]{service},(p2,method,args)->{
      if(enabled("online")&&method.getName().equals("LIZJ"))attempt("online",this::online);
      Object answer=GhostReflect.invoke(method,result,args);
      if(enabled("online")&&method.getName().equals("LIZIZ"))attempt("online",this::online);
      return answer;
     });
     // The native lazy writes this after initializer returns. Register its ownership for stop.
     synchronized(patches){if(closed)return result;patches.add(new GhostReflect.Patch(cache,value,adapter,result));}return adapter;
    });patch(cache,initializer,wrapper);
   }
  });
 }
 void apply(){
  if(closed||!flags.on("ghost"))return;
  if(enabled("read")||enabled("typing"))try{transport.install();}catch(Exception e){transport.status="ошибка: "+e.getClass().getSimpleName()+": "+e.getMessage();notice.log("IM outbound: "+e);}
  if(enabled("typing"))attempt("typing",()->lazy(GhostReflect.stat("X.0TL0","LIZIZ"),"com.ss.android.ugc.aweme.im.chatroom.api.typingindicator.ITypingStatusSenderTimer", "typing", "LIZ",false));
  if(enabled("profiles"))attempt("profiles",()->api("com.ss.android.ugc.profile.business.ci.viewer.api.ProfileViewerApiService","com.ss.android.ugc.profile.business.ci.viewer.api.IProfileViewerApi","profiles","reportView"));
  if(enabled("stories"))attempt("stories",()->api("com.ss.android.ugc.aweme.story.api.StoryApi","com.ss.android.ugc.aweme.story.api.IStoryApi","stories","reportStoryViewed"));
  if(enabled("views"))attempt("views",this::views);
  if(enabled("online"))attempt("online",this::online);
  if(enabled("read"))attempt("read",this::read);
 }

 static Object proxy(Class<?> face,Object delegate,java.util.function.BiFunction<Method,Object[],Boolean> suppress,java.util.function.Function<Method,Object> substitute){
  return Proxy.newProxyInstance(face.getClassLoader(),new Class<?>[]{face},(p,m,a)->{
   if(m.getDeclaringClass()==Object.class){switch(m.getName()){case "equals":return p==a[0];case "hashCode":return System.identityHashCode(p);case "toString":return "Re:lotus privacy adapter";}}
   if(suppress.apply(m,a))return substitute.apply(m);
   return GhostReflect.invoke(m,delegate,a);
  });
 }
 private void patch(Object owner,Field field,Object value)throws Exception{synchronized(patches){if(closed)throw new IllegalStateException("adapter stopped");patches.add(new GhostReflect.Patch(owner,field,value));installed.put(owner,Boolean.TRUE);}}
 private void lazy(Object lazy,String face,String channel,String method,boolean answer)throws Exception{
  if(installed.containsKey(lazy))return;
  Object original=GhostReflect.call(lazy,"getValue");Class<?> type=GhostReflect.type(face);
  if(original==null||!type.isInstance(original))throw new IllegalStateException("sender unavailable");
  Object value=proxy(type,original,(m,a)->{boolean stop=m.getName().equals(method)&&enabled(channel);if(stop)hit(channel);return stop;},m->answer?Boolean.TRUE:null);
  synchronized(lazy){patch(lazy,GhostReflect.field(lazy.getClass(),"LLJJIII"),value);}
 }
 private void api(String implementation,String face,String channel,String method)throws Exception{
  Object service=GhostReflect.stat(implementation,"LIZIZ");if(installed.containsKey(service))return;
  Field field=GhostReflect.field(service.getClass(),"LIZ");Object original=field.get(service);
  // Resolve the local cancellation publisher before installing. Never return null or a fabricated server success.
  final Object canceled;
  if(channel.equals("profiles"))canceled=GhostReflect.type("X.19ZK").getMethod("LJJJJJ",Iterable.class).invoke(null,Collections.emptyList());
  else canceled=GhostReflect.type("X.19X3").getMethod("LJIILLIIL",Throwable.class).invoke(null,new CancellationException("Re:lotus: story view not sent"));
  Object value=proxy(GhostReflect.type(face),original,(m,a)->{boolean stop=m.getName().equals(method)&&enabled(channel);if(stop)hit(channel);return stop;},m->canceled);
  patch(service,field,value);
 }
 /** A video's view is reported through one Retrofit service held in a static field; it is swapped for one that answers "done" and sends nothing. */
 private void views()throws Exception{
  Class<?> holder=GhostReflect.type("com.ss.android.ugc.aweme.feed.api.AwemeStatsApi");
  if(installed.containsKey(holder))return;
  Field field=GhostReflect.field(holder,"LIZIZ");Object original=field.get(null);
  Class<?> face=GhostReflect.type("com.ss.android.ugc.aweme.feed.api.AwemeStatsApi$AwemeStatsService");
  if(original==null||!face.isInstance(original))throw new IllegalStateException("stats service unavailable");
  final Object done=completedFuture();
  Object value=proxy(face,original,(m,a)->{boolean stop=enabled("views");if(stop)hit("views");return stop;},m->done);
  patch(holder,field,value);
 }
 /** A future that is already finished with nothing in it: what the stats sender waits on and then ignores. */
 private static Object completedFuture()throws Exception{
  Class<?> type=GhostReflect.type("com.google.common.util.concurrent.ListenableFuture");
  return Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(p,m,a)->{
   switch(m.getName()){
    case "isDone":return Boolean.TRUE;
    case "isCancelled":case "cancel":return Boolean.FALSE;
    case "addListener":if(a!=null&&a.length==2&&a[0] instanceof Runnable&&a[1] instanceof java.util.concurrent.Executor)((java.util.concurrent.Executor)a[1]).execute((Runnable)a[0]);return null;
    case "equals":return p==a[0];
    case "hashCode":return System.identityHashCode(p);
    case "toString":return "Re:lotus finished future";
    default:return null;
   }
  });
 }
 private void online()throws Exception{
  Object service=activityDelegate!=null?activityDelegate:GhostReflect.type("X.12Qu").getMethod("LIZ").invoke(null);
  Object session=GhostReflect.call(service,"LJIIJJI");if(session==null)throw new IllegalStateException("ожидание входа в аккаунт");
  Object reporter=GhostReflect.call(session,"LJ"),gate=GhostReflect.get(reporter,"LIZLLL");
  if(installed.containsKey(gate))return;
  Field field=GhostReflect.field(gate.getClass(),"LIZ");Object original=field.get(gate);
  Object value=proxy(GhostReflect.type("X.1KSn"),original,(m,a)->{boolean stop=m.getName().equals("LIZ")&&enabled("online");if(stop)hit("online");return stop;},m->Boolean.TRUE);
  patch(gate,field,value);
 }
 private void read()throws Exception{
  Object service=GhostReflect.type("X.06WV").getMethod("LIZ").invoke(null);
  Object kind=GhostReflect.stat("X.0Rub","TIKTOK_SOCIAL_IM");
  Object client=GhostReflect.type("com.bytedance.ies.im.core.api.proxy.IIMCoreProxyService").getMethod("LIZJ",GhostReflect.type("X.0Rub")).invoke(service,kind);
  Object sdk=GhostReflect.call(client,"LJIIJ");Object root=GhostReflect.get(sdk,"LIZ");
  Object nativeRoot=GhostReflect.call(root,"LJIIZILJ");Object domain=GhostReflect.call(nativeRoot,"getDomain");
  // LIZLLL is the native use-case API; initialize its lazy, then replace only its interface value.
  GhostReflect.call(domain,"LIZLLL");
  if(!domain.getClass().getName().equals("X.0RgK"))throw new IllegalStateException("неподдерживаемый тип сессии: "+domain.getClass().getName());
  lazy(GhostReflect.get(domain,"LJI"),"X.0RiV","read","LJLL",false);
 }
 String report(){StringBuilder s=new StringBuilder("призрак: ").append(flags.on("ghost")?"включён":"выключен").append("\nотправка IM: ").append(transport.report());for(String k:blocked.keySet())s.append("\n").append(k).append(": ").append(enabled(k)?status.getOrDefault(k,"ожидание подключения"):"выключено").append("; остановлено: ").append(blocked.get(k).get());return s.toString();}
 void close(){closed=true;transport.close();synchronized(patches){for(int i=patches.size()-1;i>=0;i--)try{patches.get(i).restore();}catch(Exception e){notice.log("Ghost restore: "+e);}patches.clear();installed.clear();}activityDelegate=null;}
}
