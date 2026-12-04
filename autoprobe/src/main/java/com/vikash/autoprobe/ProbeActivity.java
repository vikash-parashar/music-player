package com.vikash.autoprobe;

import android.app.Activity;
import android.content.ComponentName;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.os.Bundle;
import android.util.Log;

import java.util.List;

/**
 * Does what Android Auto does when the driver opens Ampli: connect to the media browser
 * service, read the root, open the root's folders, then press play on the first playable item.
 * Every step is logged with the AUTOPROBE tag; the CI script reads the log.
 */
public class ProbeActivity extends Activity {
    private static final String TAG = "AUTOPROBE";
    private MediaBrowser browser;
    private int pending = 0;
    private String firstPlayable = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.i(TAG, "START connecting");
        browser = new MediaBrowser(
                this,
                new ComponentName("com.vikash.ampli", "com.vikash.mp3player.playback.PlaybackService"),
                new MediaBrowser.ConnectionCallback() {
                    @Override public void onConnected() {
                        String root = browser.getRoot();
                        Log.i(TAG, "CONNECTED root=" + root);
                        browse(root, true);
                    }
                    @Override public void onConnectionFailed() { Log.e(TAG, "FAIL connection failed"); }
                    @Override public void onConnectionSuspended() { Log.e(TAG, "FAIL connection suspended"); }
                },
                null);
        browser.connect();
    }

    private void browse(String parentId, boolean isRoot) {
        pending++;
        browser.subscribe(parentId, new MediaBrowser.SubscriptionCallback() {
            @Override public void onChildrenLoaded(String parent, List<MediaBrowser.MediaItem> children) {
                Log.i(TAG, "CHILDREN parent=" + parent + " count=" + children.size());
                for (MediaBrowser.MediaItem item : children) {
                    Log.i(TAG, "ITEM id=" + item.getMediaId() + " title=" + item.getDescription().getTitle()
                            + " browsable=" + item.isBrowsable() + " playable=" + item.isPlayable());
                    if (isRoot && item.isBrowsable()) browse(item.getMediaId(), false);
                    if (item.isPlayable() && firstPlayable == null) firstPlayable = item.getMediaId();
                }
                browser.unsubscribe(parent);
                if (--pending == 0) finish(true);
            }
            @Override public void onError(String parent) {
                Log.e(TAG, "FAIL children error parent=" + parent);
            }
        });
    }

    private void finish(boolean browsed) {
        if (firstPlayable != null) {
            Log.i(TAG, "PLAY " + firstPlayable);
            new MediaController(this, browser.getSessionToken()).getTransportControls().playFromMediaId(firstPlayable, null);
        }
        Log.i(TAG, "OK browsed the whole tree");
    }
}
