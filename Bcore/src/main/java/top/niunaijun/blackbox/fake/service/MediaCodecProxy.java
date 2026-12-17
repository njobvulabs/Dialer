package top.niunaijun.blackbox.fake.service;

import android.content.Context;
import android.media.MediaCodec;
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
 * Proxy for Android's MediaCodec system service.
 * Hooks MediaCodec creation and operations in sandboxed apps.
 */
public class MediaCodecProxy extends BinderInvocationStub {
    private static final String TAG = "MediaCodecProxy";
    private static final String MEDIA_CODEC_SERVICE = "media_codec_service";

    public MediaCodecProxy() {
        super(BRServiceManager.get().getService(MEDIA_CODEC_SERVICE));
    }

    @Override
    protected Object getWho() {
        IBinder binder = BRServiceManager.get().getService(MEDIA_CODEC_SERVICE);
        if (binder == null) {
            Slog.e(TAG, "Failed to get MEDIA_CODEC_SERVICE binder");
            return null;
        }
        
        try {
            Object iface = null;
            
            // Try Android 5.0+ path with IMediaCodec$Stub
            try {
                iface = Reflector.on("android.media.MediaCodec$Stub").call("asInterface", binder);
            } catch (Exception e1) {
                Slog.d(TAG, "Failed IMediaCodec$Stub path, trying alternative: " + e1.getMessage());
                
                // Try direct IMediaCodec path
                try {
                    iface = Reflector.on("android.media.MediaCodec").call("asInterface", binder);
                } catch (Exception e2) {
                    Slog.d(TAG, "Failed alternative path: " + e2.getMessage());
                    
                    // Try using Class.forName and getMethod
                    try {
                        Class<?> stubClass = Class.forName("android.media.MediaCodec$Stub");
                        Method asInterfaceMethod = stubClass.getMethod("asInterface", IBinder.class);
                        iface = asInterfaceMethod.invoke(null, binder);
                    } catch (Exception e3) {
                        Slog.e(TAG, "All reflection paths failed for IMediaCodec", e3);
                        return null;
                    }
                }
            }
            
            if (iface != null) {
                Slog.d(TAG, "Successfully obtained IMediaCodec interface");
                return (IInterface) iface;
            } else {
                Slog.e(TAG, "Reflection succeeded but returned null interface");
                return null;
            }
            
        } catch (Exception e) {
            Slog.e(TAG, "Failed to get IMediaCodec interface", e);
            return null;
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(MEDIA_CODEC_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }
    
    @ProxyMethod("createByCodecName")
    public static class CreateByCodecName extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaCodec: createByCodecName called");
            if (args != null && args.length > 0) {
                // Optionally modify the codec name
            }
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("createByType")
    public static class CreateByType extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaCodec: createByType called");
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("configure")
    public static class Configure extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaCodec: configure called");
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("start")
    public static class Start extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaCodec: start called");
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("stop")
    public static class Stop extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaCodec: stop called");
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("release")
    public static class Release extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaCodec: release called");
            return method.invoke(who, args);
        }
    }
}
