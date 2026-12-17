package top.niunaijun.blackbox.fake.service;

import android.content.Context;
import android.media.MediaPlayer;
import android.os.IBinder;
import android.os.IInterface;

import java.lang.reflect.Method;

import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;
import top.niunaijun.blackbox.fake.hook.MethodHook;
import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.fake.hook.ProxyMethod;
import top.niunaijun.blackbox.utils.Reflector;
import top.niunaijun.blackbox.utils.Slog;


/**
 * Proxy for Android's MediaPlayer system service.
 * Hooks MediaPlayer creation and common operations in sandboxed apps.
 */
public class MediaPlayerProxy extends BinderInvocationStub {
    private static final String TAG = "MediaPlayerProxy";
    private static final String MEDIA_PLAYER_SERVICE = "media_player_service";

    public MediaPlayerProxy() {
        super(BRServiceManager.get().getService(MEDIA_PLAYER_SERVICE));
    }

    @Override
    protected Object getWho() {
        IBinder binder = BRServiceManager.get().getService(MEDIA_PLAYER_SERVICE);
        if (binder == null) {
            Slog.e(TAG, "Failed to get MEDIA_PLAYER_SERVICE binder");
            return null;
        }
        
        try {
            Object iface = null;
            
            // Try Android path with IMediaPlayer$Stub
            try {
                iface = Reflector.on("android.media.MediaPlayer$Stub").call("asInterface", binder);
            } catch (Exception e1) {
                Slog.d(TAG, "Failed IMediaPlayer$Stub path, trying alternative: " + e1.getMessage());
                
                // Try direct IMediaPlayer path
                try {
                    iface = Reflector.on("android.media.MediaPlayer").call("asInterface", binder);
                } catch (Exception e2) {
                    Slog.d(TAG, "Failed alternative path: " + e2.getMessage());
                    
                    // Try using Class.forName and getMethod
                    try {
                        Class<?> stubClass = Class.forName("android.media.MediaPlayer$Stub");
                        Method asInterfaceMethod = stubClass.getMethod("asInterface", IBinder.class);
                        iface = asInterfaceMethod.invoke(null, binder);
                    } catch (Exception e3) {
                        Slog.e(TAG, "All reflection paths failed for IMediaPlayer", e3);
                        return null;
                    }
                }
            }
            
            if (iface != null) {
                Slog.d(TAG, "Successfully obtained IMediaPlayer interface");
                return (IInterface) iface;
            } else {
                Slog.e(TAG, "Reflection succeeded but returned null interface");
                return null;
            }
            
        } catch (Exception e) {
            Slog.e(TAG, "Failed to get IMediaPlayer interface", e);
            return null;
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(MEDIA_PLAYER_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }
    
    @ProxyMethod("setDataSource")
    public static class SetDataSource extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaPlayer: setDataSource called");
            // Allow the method to proceed
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("prepare")
    public static class Prepare extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaPlayer: prepare called");
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("start")
    public static class Start extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaPlayer: start called");
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("pause")
    public static class Pause extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaPlayer: pause called");
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("reset")
    public static class Reset extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaPlayer: reset called");
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("stop")
    public static class Stop extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaPlayer: stop called");
            return method.invoke(who, args);
        }
    }
}
