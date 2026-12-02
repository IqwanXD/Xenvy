package rikka.shizuku;

import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;
import moe.shizuku.server.IRemoteProcess;

/** Process yang berjalan di server Shizuku (shell / root). */
public class ShizukuRemoteProcess extends Process {

    private final IRemoteProcess remote;
    private OutputStream os;
    private InputStream is;
    private InputStream es;

    public ShizukuRemoteProcess(IRemoteProcess remote) {
        this.remote = remote;
    }

    @Override
    public synchronized OutputStream getOutputStream() {
        if (os == null) {
            try {
                os = new ParcelFileDescriptor.AutoCloseOutputStream(remote.getOutputStream());
            } catch (RemoteException e) {
                throw new RuntimeException(e);
            }
        }
        return os;
    }

    @Override
    public synchronized InputStream getInputStream() {
        if (is == null) {
            try {
                is = new ParcelFileDescriptor.AutoCloseInputStream(remote.getInputStream());
            } catch (RemoteException e) {
                throw new RuntimeException(e);
            }
        }
        return is;
    }

    @Override
    public synchronized InputStream getErrorStream() {
        if (es == null) {
            try {
                es = new ParcelFileDescriptor.AutoCloseInputStream(remote.getErrorStream());
            } catch (RemoteException e) {
                throw new RuntimeException(e);
            }
        }
        return es;
    }

    @Override
    public int waitFor() {
        try {
            return remote.waitFor();
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public boolean waitFor(long timeout, TimeUnit unit) {
        try {
            return remote.waitForTimeout(timeout, unit.name());
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public int exitValue() {
        try {
            return remote.exitValue();
        } catch (RemoteException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void destroy() {
        try {
            remote.destroy();
        } catch (RemoteException ignored) {
        }
    }

    public boolean alive() {
        try {
            return remote.alive();
        } catch (RemoteException e) {
            return false;
        }
    }
}
