package moe.shizuku.server;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

/** Proses jarak jauh yang dibuat server Shizuku. */
public interface IRemoteProcess extends IInterface {
    String DESCRIPTOR = "moe.shizuku.server.IRemoteProcess";

    int TRANSACTION_getOutputStream = 1;
    int TRANSACTION_getInputStream = 2;
    int TRANSACTION_getErrorStream = 3;
    int TRANSACTION_waitFor = 4;
    int TRANSACTION_exitValue = 5;
    int TRANSACTION_destroy = 6;
    int TRANSACTION_alive = 7;
    int TRANSACTION_waitForTimeout = 8;

    ParcelFileDescriptor getOutputStream() throws RemoteException;

    ParcelFileDescriptor getInputStream() throws RemoteException;

    ParcelFileDescriptor getErrorStream() throws RemoteException;

    int waitFor() throws RemoteException;

    int exitValue() throws RemoteException;

    void destroy() throws RemoteException;

    boolean alive() throws RemoteException;

    boolean waitForTimeout(long timeout, String unitName) throws RemoteException;

    abstract class Stub extends Binder implements IRemoteProcess {

        public static IRemoteProcess asInterface(IBinder obj) {
            if (obj == null) {
                return null;
            }
            IInterface local = obj.queryLocalInterface(DESCRIPTOR);
            if (local instanceof IRemoteProcess) {
                return (IRemoteProcess) local;
            }
            return new Proxy(obj);
        }

        @Override
        public IBinder asBinder() {
            return this;
        }

        static class Proxy implements IRemoteProcess {
            private final IBinder remote;

            Proxy(IBinder remote) {
                this.remote = remote;
            }

            @Override
            public IBinder asBinder() {
                return remote;
            }

            private ParcelFileDescriptor readFd(int code) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(code, data, reply, 0);
                    reply.readException();
                    if (reply.readInt() != 0) {
                        return ParcelFileDescriptor.CREATOR.createFromParcel(reply);
                    }
                    return null;
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            private int readInt(int code) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(code, data, reply, 0);
                    reply.readException();
                    return reply.readInt();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            private void callVoid(int code) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    remote.transact(code, data, reply, 0);
                    reply.readException();
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }

            @Override
            public ParcelFileDescriptor getOutputStream() throws RemoteException {
                return readFd(TRANSACTION_getOutputStream);
            }

            @Override
            public ParcelFileDescriptor getInputStream() throws RemoteException {
                return readFd(TRANSACTION_getInputStream);
            }

            @Override
            public ParcelFileDescriptor getErrorStream() throws RemoteException {
                return readFd(TRANSACTION_getErrorStream);
            }

            @Override
            public int waitFor() throws RemoteException {
                return readInt(TRANSACTION_waitFor);
            }

            @Override
            public int exitValue() throws RemoteException {
                return readInt(TRANSACTION_exitValue);
            }

            @Override
            public void destroy() throws RemoteException {
                callVoid(TRANSACTION_destroy);
            }

            @Override
            public boolean alive() throws RemoteException {
                return readInt(TRANSACTION_alive) != 0;
            }

            @Override
            public boolean waitForTimeout(long timeout, String unitName) throws RemoteException {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(DESCRIPTOR);
                    data.writeLong(timeout);
                    data.writeString(unitName);
                    remote.transact(TRANSACTION_waitForTimeout, data, reply, 0);
                    reply.readException();
                    return reply.readInt() != 0;
                } finally {
                    reply.recycle();
                    data.recycle();
                }
            }
        }
    }
}
