package com.termux.app.api.file;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.BadParcelableException;
import android.os.Parcel;
import android.os.Parcelable;

import com.termux.R;
import com.termux.app.ui.FileReceiverDialogState;
import com.termux.shared.logger.Logger;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class FileReceiverActivityTest {

    public static final class BrokenExtraParcelable implements Parcelable {
        @Override
        public int describeContents() {
            return 0;
        }

        @Override
        public void writeToParcel(Parcel dest, int flags) {
            dest.writeInt(1);
        }

        public static final Creator<BrokenExtraParcelable> CREATOR = new Creator<BrokenExtraParcelable>() {
            @Override
            public BrokenExtraParcelable createFromParcel(Parcel in) {
                throw new BadParcelableException("ClassNotFoundException reading xg.r0");
            }

            @Override
            public BrokenExtraParcelable[] newArray(int size) {
                return new BrokenExtraParcelable[size];
            }
        };
    }

    @Test
    public void testIsSharedTextAnUrl() {
        List<String> validUrls = new ArrayList<>();
        validUrls.add("http://example.com");
        validUrls.add("https://example.com");
        validUrls.add("https://example.com/path/parameter=foo");
        validUrls.add("magnet:?xt=urn:btih:d540fc48eb12f2833163eed6421d449dd8f1ce1f&dn=Ubuntu+desktop+19.04+%2864bit%29&tr=udp%3A%2F%2Ftracker.openbittorrent.com%3A80&tr=udp%3A%2F%2Ftracker.publicbt.com%3A80&tr=udp%3A%2F%2Ftracker.ccc.de%3A80");
        for (String url : validUrls) {
            Assert.assertTrue(FileReceiverActivity.isSharedTextAnUrl(url));
        }

        List<String> invalidUrls = new ArrayList<>();
        invalidUrls.add("a test with example.com");
        invalidUrls.add("");
        invalidUrls.add(null);
        for (String url : invalidUrls) {
            Assert.assertFalse(FileReceiverActivity.isSharedTextAnUrl(url));
        }
    }

    @Test
    public void testOnResumeSurvivesForeignUnparcelableExtrasEvenUnderVerboseLogging() {
        Context context = RuntimeEnvironment.getApplication();
        int previousLevel = Logger.getLogLevel();
        Logger.setLogLevel(context, Logger.LOG_LEVEL_VERBOSE);
        try {
            Intent raw = new Intent(Intent.ACTION_VIEW, Uri.parse("file:///nonexistent/test.txt"));
            raw.putExtra("foreign_extra", new BrokenExtraParcelable());
            Parcel parcel = Parcel.obtain();
            Intent tainted;
            try {
                raw.writeToParcel(parcel, 0);
                parcel.setDataPosition(0);
                tainted = Intent.CREATOR.createFromParcel(parcel);
                tainted.setExtrasClassLoader(new ClassLoader(null) {});
            } finally {
                parcel.recycle();
            }

            Assert.assertNull(FileReceiverActivity.getStringExtraSafe(tainted, Intent.EXTRA_TEXT));
            Assert.assertNull(FileReceiverActivity.getParcelableUriExtraSafe(tainted, Intent.EXTRA_STREAM));
            Assert.assertEquals(Uri.parse("file:///nonexistent/test.txt"), FileReceiverActivity.getDataUriSafe(tainted));

            Robolectric.buildActivity(FileReceiverActivity.class, tainted).setup();
        } finally {
            Logger.setLogLevel(context, previousLevel);
        }
    }

    @Test
    public void testMissingFileUriSetsComposeErrorState() {
        Intent viewMissing = new Intent(Intent.ACTION_VIEW, Uri.parse("file:///nonexistent/missing.txt"));
        FileReceiverActivity activity = Robolectric.buildActivity(FileReceiverActivity.class, viewMissing).setup().get();

        FileReceiverDialogState state = activity.getDialogState();
        Assert.assertTrue(state instanceof FileReceiverDialogState.Error);

        String message = ((FileReceiverDialogState.Error) state).getMessage();
        String sentinel = "__FILE_RECEIVER_ERR__";
        String template = activity.getString(R.string.error_file_receiver_cannot_open_file, sentinel);
        String expectedPrefix = template.substring(0, template.indexOf(sentinel));
        Assert.assertTrue(message.startsWith(expectedPrefix));
    }
}
