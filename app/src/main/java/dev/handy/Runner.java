package dev.handy;

import android.app.Service;
import android.content.Intent;
import android.os.*;

public class Runner extends Service {
    final HandlerThread worker=new HandlerThread("script");
    public void onCreate(){super.onCreate();worker.start();}
    public IBinder onBind(Intent i){
        return new Messenger(new Handler(worker.getLooper(), request->{
            Handler watchdog=new Handler(getMainLooper());
            Runnable stop=()->android.os.Process.killProcess(android.os.Process.myPid());
            watchdog.postDelayed(stop,4500);
            Message reply=Message.obtain();
            try {
                Bundle args=request.getData();
                reply.getData().putString("ok", Engine.run(args.getString("js"),args.getString("text")));
            } catch(Throwable e) {
                String err=e.toString();
                reply.getData().putString("error",err.substring(0,Math.min(400,err.length())));
            }
            watchdog.removeCallbacks(stop);
            try {request.replyTo.send(reply);} catch(RemoteException ignored){}
            return true;
        })).getBinder();
    }
    public void onDestroy(){worker.quit();super.onDestroy();}
}
