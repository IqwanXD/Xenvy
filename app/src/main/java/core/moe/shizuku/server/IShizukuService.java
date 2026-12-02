package moe.shizuku.server;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

/** Antarmuka AIDL server Shizuku (subset yang dipakai aplikasi). Kode transaksi sama dengan Shizuku 12.x. */
public interface IShizukuService extends IInterface {
    String DESCRIPTOR = "moe.shizuku.server.IShizukuService";

    int TRANSACTION_getVersion = 3;
    int TRANSACTION_getUid = 4;
    int TRANSACTION_checkPermission = 5;
    int TRANSACTION_newProcess = 8;
    int TRANSACTION_attachApplication = 14;
    int TRANSACTION_requestPermission = 15;
    int TRANSACTION_checkSelfPermission = 16;
    int TRANSACTION_shouldShowRequestPermissionRationale = 17;
    int TRANSACTION_exit = 101;

    int getVersion() throws RemoteException;

    int getUid() throws RemoteException;

    int checkPermission(String permission) throws RemoteException;

    IRemoteProcess newProcess(String[] cmd, String[] env, String dir) throws RemoteException;

    void attachApplication(IShizukuApplication application, String packageName) throws RemoteException;

    void requestPermission(int requestCode) throws RemoteException;

    boolean checkSelfPermission() throws RemoteException;

    boolean shouldShowRequestPermissionRationale() throws RemoteException;

    void exit() throws RemoteException;

    abstract class Stub extends Binder implements IShizukuService {

        public static IShizukuService asInterface(IBinder obj) {
            if (obj == null) {
                return null;
            }
            IInterface local = obj.queryLocalInterface(DESCRIPTOR);
            if (local instanceof IShizukuService) {
                return (IShizukuService) local;
            }
            return new Proxy(obj);
        }

        @Override
        public IBinder asBinder() {
            return this;
        }

        static class Proxy implements IShizukuService {
            private final IBinder remote;

            Proxy(IBinder remote) {
                this.remote = remote;
            }

            @Override
            public IBinder asBinder() {
                return remote;
            }

            @Override
            public int getVersion() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_getVersion, data, reply, 0);
                    reply.readException();
                    return reply.readInt();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public int getUid() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_getUid, data, reply, 0);
                    reply.readException();
                    return reply.readInt();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public int checkPermission(String permission) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeString(permission);
                    remote.transact(TRANSACTION_checkPermission, data, reply, 0);
                    reply.readException();
                    return reply.readInt();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public IRemoteProcess newProcess(String[] cmd, String[] env, String dir) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeStringArray(cmd);
                    data.writeStringArray(env);
                    data.writeString(dir);
                    remote.transact(TRANSACTION_newProcess, data, reply, 0);
                    reply.readException();
                    return IRemoteProcess.Stub.asInterface(reply.readStrongBinder());
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public void attachApplication(IShizukuApplication application, String packageName) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeStrongBinder(application != null ? application.asBinder() : null);
                    data.writeString(packageName);
                    remote.transact(TRANSACTION_attachApplication, data, reply, 0);
                    reply.readException();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public void requestPermission(int requestCode) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeInt(requestCode);
                    remote.transact(TRANSACTION_requestPermission, data, reply, 0);
                    reply.readException();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public boolean checkSelfPermission() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_checkSelfPermission, data, reply, 0);
                    reply.readException();
                    return reply.readInt() != 0;
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public boolean shouldShowRequestPermissionRationale() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_shouldShowRequestPermissionRationale, data, reply, 0);
                    reply.readException();
                    return reply.readInt() != 0;
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public void exit() throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(TRANSACTION_exit, data, reply, 0);
                    reply.readException();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }
        }
    }
}
