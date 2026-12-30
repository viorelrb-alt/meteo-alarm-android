package ro.meteoalarm.android;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Hands the downloaded update to the system installer, and the exported diary (Log) to the app the
 * user shares it with (read only, with a granted permission).
 */
public final class ApkProvider extends ContentProvider {
	static final String AUTHORITY = "ro.meteoalarm.android.update";
	static final String NAME = "MeteoAlarmAndroid-update.apk";

	static File file(android.content.Context c) {
		File dir = new File(c.getCacheDir(), "update");
		dir.mkdirs();
		return new File(dir, NAME);
	}

	static Uri uri() {
		return Uri.parse("content://" + AUTHORITY + "/" + NAME);
	}

	/** v2.344: the app's picture, sent with "Send the app", as content://…/share/meteo-alarm.jpg. */
	static final String PICTURE = "meteo-alarm.jpg";

	static File pictureFile(android.content.Context c) {
		return new File(new File(c.getCacheDir(), "share"), PICTURE);
	}

	static Uri pictureUri() {
		return Uri.parse("content://" + AUTHORITY + "/share/" + PICTURE);
	}

	/** The exported diary NAME (in the cache), shared as content://…/log/NAME. */
	static Uri logUri(String name) {
		return Uri.parse("content://" + AUTHORITY + "/log/" + name);
	}

	/** v4.10: the compass window's picture, shared as content://…/shot/busola.png. */
	static final String SHOT = "busola.png";

	static Uri shotUri() {
		return Uri.parse("content://" + AUTHORITY + "/shot/" + SHOT);
	}

	/** v4.30: the exported data file NAME (in the cache), shared as content://…/data/NAME. */
	static Uri dataUri(String name) {
		return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("data").appendPath(name).build();
	}

	/**
	 * v3.030.03: a data file's name is in the app's language (spaces, any letters), so only what could
	 * leave the folder is refused.
	 */
	private static boolean dataName(String name) {
		return name.endsWith(".json") && name.indexOf('/') < 0 && name.indexOf('\\') < 0 && name.indexOf('\0') < 0 && !name.startsWith(".");
	}

	/** The file behind URI; an address the app does not give out is an error, never another file. */
	private File target(Uri uri) throws FileNotFoundException {
		java.util.List<String> seg = uri.getPathSegments();
		if (seg.size() == 2 && seg.get(0).equals("share") && seg.get(1).equals(PICTURE)) return pictureFile(getContext());
		if (seg.size() == 2 && seg.get(0).equals("shot") && seg.get(1).equals(SHOT)) return new File(new File(getContext().getCacheDir(), "shot"), SHOT);
		if (seg.size() == 2 && seg.get(0).equals("log") && seg.get(1).matches("[A-Za-z0-9._-]+\\.txt"))
			return new File(new File(getContext().getCacheDir(), "log"), seg.get(1));
		if (seg.size() == 2 && seg.get(0).equals("data") && dataName(seg.get(1)))
			return new File(new File(getContext().getCacheDir(), "data"), seg.get(1));
		if (seg.size() == 1 && seg.get(0).equals(NAME)) return file(getContext());
		throw new FileNotFoundException(String.valueOf(uri));
	}

	@Override
	public boolean onCreate() {
		return true;
	}

	@Override
	public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
		return ParcelFileDescriptor.open(target(uri), ParcelFileDescriptor.MODE_READ_ONLY);
	}

	@Override
	public String getType(Uri uri) {
		String n;
		try {
			n = target(uri).getName();
		} catch (FileNotFoundException e) {
			return null;
		}
		return n.endsWith(".txt") ? "text/plain" : n.endsWith(".json") ? "application/json" : n.endsWith(".png") ? "image/png" : n.endsWith(".jpg") ? "image/jpeg" : "application/vnd.android.package-archive";
	}

	@Override
	public Cursor query(Uri uri, String[] projection, String sel, String[] args, String sort) {
		MatrixCursor c = new MatrixCursor(new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE });
		File f;
		try {
			f = target(uri);
		} catch (FileNotFoundException e) {
			return c;
		}
		c.addRow(new Object[] { f.getName(), f.length() });
		return c;
	}

	@Override
	public Uri insert(Uri uri, ContentValues v) {
		return null;
	}

	@Override
	public int delete(Uri uri, String sel, String[] args) {
		return 0;
	}

	@Override
	public int update(Uri uri, ContentValues v, String sel, String[] args) {
		return 0;
	}
}
