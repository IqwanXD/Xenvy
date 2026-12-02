package rikka.shizuku;

import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import moe.shizuku.server.IShizukuApplication;
import moe.shizuku.server.IShizukuService;

/** API Shizuku (subset) berdasarkan Shizuku 12.x. Tanpa library eksternal. */
public class Shizuku {

    private static final String TAG = "Shizuku";

    private static IBinder binder;
    private static IShizukuService service;
    private static int serverUid = -1;
    private static int serverApiVersion = -1;
    private static int serverPatchVersion = -1;
    private static String serverContext;
    private static boolean permissionGranted;
    private static boolean shouldShowRequestPermissionRationale;
    private static boolean preV11;
    private static boolean binderReady;

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static final IShizukuApplication SHIZUKU_APPLICATION = new IShizukuApplication.Stub() {
        @Override
        public void bindApplication(Bundle bundle) {
            serverUid = bundle.getInt("shizuku:attach-reply-uid", -1);
            serverApiVersion = bundle.getInt("shizuku:attach-reply-version", -1);
            serverPatchVersion = bundle.getInt("shizuku:attach-reply-patch-version", -1);
            serverContext = bundle.getString("shizuku:attach-reply-secontext");
            permissionGranted = bundle.getBoolean("shizuku:attach-reply-permission-granted", false);
            shouldShowRequestPermissionRationale =
                    bundle.getBoolean("shizuku:attach-reply-should-show-request-permission-rationale", false);
            binderReady = true;
            scheduleBinderReceivedListeners();
        }

        @Override
        public void dispatchRequestPermissionResult(int requestCode, Bundle bundle) {
            boolean allowed = bundle.getBoolean("shizuku:request-permission-reply-allowed", false);
            scheduleRequestPermissionResultListener(requestCode, allowed ? 0 : -1);
        }
    };

    private static final IBinder.DeathRecipient DEATH_RECIPIENT = new IBinder.DeathRecipient() {
        @Override
        public void binderDied() {
            binderReady = false;
            onBinderReceived(null, null);
        }
    };

    public interface OnBinderReceivedListener {
        void onBinderReceived();
    }

    public interface OnBinderDeadListener {
        void onBinderDead();
    }

    public interface OnRequestPermissionResultListener {
        void onRequestPermissionResult(int requestCode, int grantResult);
    }

    private static final List<OnBinderReceivedListener> RECEIVED_LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<OnBinderDeadListener> DEAD_LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<OnRequestPermissionResultListener> PERMISSION_LISTENERS =
            new CopyOnWriteArrayList<>();

    private Shizuku() {
    }

    /** Dipanggil ShizukuProvider saat manager mengirim binder. */
    public static void onBinderReceived(IBinder newBinder, String packageName) {
        if (binder == newBinder) {
            return;
        }
        if (newBinder == null) {
            binder = null;
            service = null;
            serverUid = -1;
            serverApiVersion = -1;
            serverContext = null;
            scheduleBinderDeadListeners();
            return;
        }
        if (binder != null) {
            binder.unlinkToDeath(DEATH_RECIPIENT, 0);
        }
        binder = newBinder;
        service = IShizukuService.Stub.asInterface(newBinder);
        try {
            newBinder.linkToDeath(DEATH_RECIPIENT, 0);
        } catch (RemoteException ignored) {
        }

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(IShizukuService.DESCRIPTOR);
            data.writeStrongBinder(SHIZUKU_APPLICATION.asBinder());
            data.writeString(packageName);
            boolean ok = newBinder.transact(IShizukuService.TRANSACTION_attachApplication, data, reply, 0);
            preV11 = !ok;
            reply.readException();
        } catch (Throwable t) {
            Log.w(TAG, Log.getStackTraceString(t));
        } finally {
            reply.recycle();
            data.recycle();
        }
        if (preV11) {
            binderReady = true;
            scheduleBinderReceivedListeners();
        }
    }

    public static void addBinderReceivedListener(OnBinderReceivedListener listener) {
        RECEIVED_LISTENERS.add(listener);
    }

    public static void addBinderReceivedListenerSticky(final OnBinderReceivedListener listener) {
        RECEIVED_LISTENERS.add(listener);
        if (binderReady) {
            postToMain(new Runnable() {
                @Override
                public void run() {
                    listener.onBinderReceived();
                }
            });
        }
    }

    public static boolean removeBinderReceivedListener(OnBinderReceivedListener listener) {
        return RECEIVED_LISTENERS.remove(listener);
    }

    public static void addBinderDeadListener(OnBinderDeadListener listener) {
        DEAD_LISTENERS.add(listener);
    }

    public static boolean removeBinderDeadListener(OnBinderDeadListener listener) {
        return DEAD_LISTENERS.remove(listener);
    }

    public static void addRequestPermissionResultListener(OnRequestPermissionResultListener listener) {
        PERMISSION_LISTENERS.add(listener);
    }

    public static boolean removeRequestPermissionResultListener(OnRequestPermissionResultListener listener) {
        return PERMISSION_LISTENERS.remove(listener);
    }

    static void scheduleRequestPermissionResultListener(final int requestCode, final int grantResult) {
        postToMain(new Runnable() {
            @Override
            public void run() {
                for (OnRequestPermissionResultListener l : PERMISSION_LISTENERS) {
                    l.onRequestPermissionResult(requestCode, grantResult);
                }
            }
        });
    }

    private static void scheduleBinderReceivedListeners() {
        postToMain(new Runnable() {
            @Override
            public void run() {
                for (OnBinderReceivedListener l : RECEIVED_LISTENERS) {
                    l.onBinderReceived();
                }
            }
        });
    }

    private static void scheduleBinderDeadListeners() {
        postToMain(new Runnable() {
            @Override
            public void run() {
                for (OnBinderDeadListener l : DEAD_LISTENERS) {
                    l.onBinderDead();
                }
            }
        });
    }

    private static void postToMain(Runnable r) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            r.run();
        } else {
            MAIN_HANDLER.post(r);
        }
    }

    protected static IShizukuService requireService() {
        if (service == null) {
            throw new IllegalStateException("binder haven't been received");
        }
        return service;
    }

    public static IBinder getBinder() {
        return binder;
    }

    public static boolean pingBinder() {
        return binder != null && binder.pingBinder();
    }

    public static ShizukuRemoteProcess newProcess(String[] cmd, String[] env, String dir) {
        try {
            return new ShizukuRemoteProcess(requireService().newProcess(cmd, env, dir));
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    public static int getUid() {
        if (serverUid != -1) {
            return serverUid;
        }
        try {
            serverUid = requireService().getUid();
            return serverUid;
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    public static int getVersion() {
        if (serverApiVersion != -1) {
            return serverApiVersion;
        }
        try {
            serverApiVersion = requireService().getVersion();
            return serverApiVersion;
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    public static int getServerPatchVersion() {
        return serverPatchVersion;
    }

    public static String getSELinuxContext() {
        return serverContext;
    }

    public static boolean isPreV11() {
        return preV11;
    }

    /** 0 = PERMISSION_GRANTED, -1 = PERMISSION_DENIED. */
    public static int checkSelfPermission() {
        if (permissionGranted) {
            return 0;
        }
        try {
            permissionGranted = requireService().checkSelfPermission();
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
        return permissionGranted ? 0 : -1;
    }

    public static boolean shouldShowRequestPermissionRationale() {
        if (permissionGranted) {
            return false;
        }
        if (shouldShowRequestPermissionRationale) {
            return true;
        }
        try {
            shouldShowRequestPermissionRationale = requireService().shouldShowRequestPermissionRationale();
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
        return shouldShowRequestPermissionRationale;
    }

    public static void requestPermission(int requestCode) {
        try {
            requireService().requestPermission(requestCode);
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    public static void exit() {
        try {
            requireService().exit();
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }
}
