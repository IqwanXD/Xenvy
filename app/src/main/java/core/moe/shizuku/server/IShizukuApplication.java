package moe.shizuku.server;

import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Parcel;
import android.os.RemoteException;

/** Callback yang dipanggil server Shizuku ke aplikasi kita. */
public interface IShizukuApplication extends IInterface {
    String DESCRIPTOR = "moe.shizuku.server.IShizukuApplication";

    int TRANSACTION_bindApplication = 2;
    int TRANSACTION_dispatchRequestPermissionResult = 3;

    void bindApplication(Bundle bundle) throws RemoteException;

    void dispatchRequestPermissionResult(int requestCode, Bundle data) throws RemoteException;

    abstract class Stub extends Binder implements IShizukuApplication {

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        @Override
        public IBinder asBinder() {
            return this;
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                reply.writeString(DESCRIPTOR);
                return true;
            }
            switch (code) {
                case TRANSACTION_bindApplication: {
                    data.enforceInterface(DESCRIPTOR);
                    Bundle bundle = data.readInt() != 0 ? Bundle.CREATOR.createFromParcel(data) : null;
                    bindApplication(bundle);
                    reply.writeNoException();
                    return true;
                }
                case TRANSACTION_dispatchRequestPermissionResult: {
                    data.enforceInterface(DESCRIPTOR);
                    int requestCode = data.readInt();
                    Bundle bundle = data.readInt() != 0 ? Bundle.CREATOR.createFromParcel(data) : null;
                    dispatchRequestPermissionResult(requestCode, bundle);
                    reply.writeNoException();
                    return true;
                }
                default:
                    return super.onTransact(code, data, reply, flags);
            }
        }
    }
}
