package android.service.quicksettings;
public class TileService extends android.app.Service {
    public android.os.IBinder onBind(android.content.Intent i) { return null; }
    public void onStartListening() {}
    public void onClick() {}
    public final Tile getQsTile() { return null; }
    public final void startActivityAndCollapse(android.content.Intent i) {}
    public final void startActivityAndCollapse(android.app.PendingIntent i) {}
    public static final void requestListeningState(android.content.Context c, android.content.ComponentName n) {}
}
