package com.termux.shared.data;

import android.content.Intent;
import android.net.Uri;
import android.os.BadParcelableException;
import android.os.Bundle;
import android.os.Parcel;
import android.os.Parcelable;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.Serializable;

@RunWith(RobolectricTestRunner.class)
public class IntentUtilsTest {

    public static class ForeignSerializable implements Serializable {
        private static final long serialVersionUID = 1L;
    }

    public static final class ThrowingParcelable implements Parcelable {
        @Override
        public int describeContents() {
            return 0;
        }

        @Override
        public void writeToParcel(Parcel dest, int flags) {
            dest.writeInt(1);
        }

        public static final Creator<ThrowingParcelable> CREATOR = new Creator<ThrowingParcelable>() {
            @Override
            public ThrowingParcelable createFromParcel(Parcel in) {
                throw new BadParcelableException("ClassNotFoundException reading xg.r0");
            }

            @Override
            public ThrowingParcelable[] newArray(int size) {
                return new ThrowingParcelable[size];
            }
        };
    }

    private static Intent createUnparcelableIntent(Uri dataUri) {
        Intent raw = new Intent(Intent.ACTION_VIEW, dataUri);
        raw.putExtra("samsung_myfiles_extra", new ForeignSerializable());
        raw.putExtra("broken_parcelable", new ThrowingParcelable());
        Parcel parcel = Parcel.obtain();
        try {
            raw.writeToParcel(parcel, 0);
            parcel.setDataPosition(0);
            Intent tainted = Intent.CREATOR.createFromParcel(parcel);
            tainted.setExtrasClassLoader(new ClassLoader(null) {});
            return tainted;
        } finally {
            parcel.recycle();
        }
    }

    private static Bundle createUnparcelableBundle() {
        Bundle source = new Bundle();
        source.putParcelable("bad_key", new ThrowingParcelable());
        Parcel parcel = Parcel.obtain();
        try {
            parcel.writeBundle(source);
            parcel.setDataPosition(0);
            Bundle unparcelled = parcel.readBundle(new ClassLoader(null) {});
            Assert.assertNotNull(unparcelled);
            unparcelled.setClassLoader(new ClassLoader(null) {});
            return unparcelled;
        } finally {
            parcel.recycle();
        }
    }

    @Test
    public void testIntentAndBundleInspectorsSurviveBadParcelable() {
        Intent taintedIntent = createUnparcelableIntent(Uri.parse("content://com.sec.android.app.myfiles/test.txt"));
        String intentStr = IntentUtils.getIntentString(taintedIntent);
        Assert.assertNotNull(intentStr);
        Assert.assertTrue(intentStr.contains("Bundle["));

        String bundleStr = IntentUtils.getBundleString(createUnparcelableBundle());
        Assert.assertNotNull(bundleStr);
        Assert.assertTrue(bundleStr.contains("Bundle["));
    }

    @Test
    public void testExtraHelpersReturnDefaultOnBadParcelable() throws Exception {
        Intent taintedIntent = createUnparcelableIntent(Uri.parse("content://com.sec.android.app.myfiles/test.txt"));

        Assert.assertEquals("fallback", IntentUtils.getStringExtraIfSet(taintedIntent, "missing", "fallback"));
        Assert.assertNull(IntentUtils.getStringExtraIfSet(taintedIntent, "missing", null));
        Assert.assertEquals(Integer.valueOf(7), IntentUtils.getIntegerExtraIfSet(taintedIntent, "missing", 7));
        Assert.assertArrayEquals(new String[]{"a"}, IntentUtils.getStringArrayExtraIfSet(taintedIntent, "missing", new String[]{"a"}));

        Assert.assertNull(IntentUtils.getIntentString(null));
        Assert.assertEquals("Bundle[]", IntentUtils.getBundleString(null));
        Assert.assertEquals("fallback", IntentUtils.getStringExtraIfSet(null, "missing", "fallback"));
        Assert.assertNull(IntentUtils.getStringExtraIfSet(null, "missing", null));
        Assert.assertEquals(Integer.valueOf(7), IntentUtils.getIntegerExtraIfSet(null, "missing", 7));
        Assert.assertArrayEquals(new String[]{"a"}, IntentUtils.getStringArrayExtraIfSet(null, "missing", new String[]{"a"}));
    }
}
