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

	/** A name without spaces (any kind), in one Unicode form: what the address holds. */
	static String clean(String name) {
		return java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFC).replaceAll("[\\s\\u00a0\\u202f]", "_");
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
		// no spaces in the address (a mail app may cut it there); query() still gives the real name
		return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("data").appendPath(clean(name)).build();
	}

	/**
	 * v3.030.03: a data file's name is in the app's language (spaces, any letters), so only what could
	 * leave the folder is refused.
	 */
	private static boolean dataName(String name) {
		return (name.endsWith(".json") || name.endsWith(ParcelCopy.EXT)) && name.indexOf('/') < 0 && name.indexOf('\\') < 0 && name.indexOf('\0') < 0 && !name.startsWith(".");
	}

	/** The file behind URI; an address the app does not give out is an error, never another file. */
	private File target(Uri uri) throws FileNotFoundException {
		java.util.List<String> seg = uri.getPathSegments();
		if (seg.size() == 2 && seg.get(0).equals("share") && seg.get(1).equals(PICTURE)) return pictureFile(getContext());
		if (seg.size() == 2 && seg.get(0).equals("shot") && seg.get(1).equals(SHOT)) return new File(new File(getContext().getCacheDir(), "shot"), SHOT);
		if (seg.size() == 2 && seg.get(0).equals("log") && seg.get(1).matches("[A-Za-z0-9._-]+\\.txt"))
			return new File(new File(getContext().getCacheDir(), "log"), seg.get(1));
		if (seg.size() == 2 && seg.get(0).equals("data") && dataName(seg.get(1))) {
			File dir = new File(getContext().getCacheDir(), "data");
			File[] all = dir.listFiles();
			if (all != null) for (File f : all) if (clean(f.getName()).equals(clean(seg.get(1)))) return f;
			File spaced = new File(dir, seg.get(1).replace('_', ' ')); // the name as it was made (a listing may spell it otherwise)
			return spaced.exists() ? spaced : new File(dir, seg.get(1));
		}
		if (seg.size() == 1 && seg.get(0).equals(NAME)) return file(getContext());
		throw new FileNotFoundException(String.valueOf(uri));
	}

	@Override
	public boolean onCreate() {
		return true;
	}

	@Override
	public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
		try {
			ParcelFileDescriptor d = ParcelFileDescriptor.open(target(uri), ParcelFileDescriptor.MODE_READ_ONLY);
			Log.i(getContext(), "PROVIDER", "openFile " + uri.getLastPathSegment() + " de la " + who() + " mod " + mode + " ok");
			return d;
		} catch (FileNotFoundException e) {
			Log.i(getContext(), "PROVIDER", "openFile " + uri + " de la " + who() + " lipsește");
			throw e;
		}
	}

	/** The app that asks (for the log, when a mail app does not attach the file). */
	private String who() {
		try {
			String p = getCallingPackage();
			return p == null ? "?" : p;
		} catch (Exception e) {
			return "?";
		}
	}

	@Override
	public String getType(Uri uri) {
		String n;
		try {
			n = target(uri).getName();
		} catch (FileNotFoundException e) {
			return null;
		}
		String t = n.endsWith(".txt") ? "text/plain" : n.endsWith(".json") ? "application/json" : n.endsWith(ParcelCopy.EXT) ? ParcelCopy.MIME : n.endsWith(".png") ? "image/png" : n.endsWith(".jpg") ? "image/jpeg" : "application/vnd.android.package-archive";
		Log.i(getContext(), "PROVIDER", "getType " + n + " de la " + who() + " = " + t);
		return t;
	}

	/** Only the columns asked for, in the order asked (a mail app that reads by position got the wrong one before). */
	@Override
	public Cursor query(Uri uri, String[] projection, String sel, String[] args, String sort) {
		String[] cols = projection == null || projection.length == 0 ? new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE } : projection;
		MatrixCursor c = new MatrixCursor(cols);
		File f;
		try {
			f = target(uri);
		} catch (FileNotFoundException e) {
			Log.i(getContext(), "PROVIDER", "query " + uri + " de la " + who() + " lipsește");
			return c;
		}
		Object[] row = new Object[cols.length];
		for (int k = 0; k < cols.length; k++) {
			if (OpenableColumns.DISPLAY_NAME.equals(cols[k])) row[k] = f.getName();
			else if (OpenableColumns.SIZE.equals(cols[k])) row[k] = f.length();
			else row[k] = null;
		}
		c.addRow(row);
		Log.i(getContext(), "PROVIDER", "query " + f.getName() + " " + f.length() + " B de la " + who() + " coloane " + java.util.Arrays.toString(cols));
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
