package top.niunaijun.blackbox.fake.service;

import android.content.Context;
import android.media.MediaDrm;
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
 * Proxy for Android's MediaDrm system service.
 * Hooks MediaDrm creation and operations in sandboxed apps for DRM-protected video.
 */
public class MediaDrmProxy extends BinderInvocationStub {
    private static final String TAG = "MediaDrmProxy";
    private static final String MEDIA_DRM_SERVICE = "media_drm_service";

    public MediaDrmProxy() {
        super(BRServiceManager.get().getService(MEDIA_DRM_SERVICE));
    }

    @Override
    protected Object getWho() {
        IBinder binder = BRServiceManager.get().getService(MEDIA_DRM_SERVICE);
        if (binder == null) {
            Slog.e(TAG, "Failed to get MEDIA_DRM_SERVICE binder");
            return null;
        }
        
        try {
            Object iface = null;
            
            // Try Android 4.3+ path with MediaDrm
            try {
                iface = Reflector.on("android.media.MediaDrm").call("newInstance", "uuid");
            } catch (Exception e1) {
                Slog.d(TAG, "Failed MediaDrm path: " + e1.getMessage());
                return null;
            }
            
            if (iface != null) {
                Slog.d(TAG, "Successfully obtained MediaDrm interface");
                return iface;
            } else {
                Slog.e(TAG, "Reflection succeeded but returned null interface");
                return null;
            }
            
        } catch (Exception e) {
            Slog.e(TAG, "Failed to get MediaDrm interface", e);
            return null;
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(MEDIA_DRM_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }
    
    @ProxyMethod("getKeyRequest")
    public static class GetKeyRequest extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaDrm: getKeyRequest called");
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("release")
    public static class Release extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaDrm: release called");
            return method.invoke(who, args);
        }
    }
    
    @ProxyMethod("getProvisionRequest")
    public static class GetProvisionRequest extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Slog.d(TAG, "MediaDrm: getProvisionRequest called");
            return method.invoke(who, args);
        }
    }
}
