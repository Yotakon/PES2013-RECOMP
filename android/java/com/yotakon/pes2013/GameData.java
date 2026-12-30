package com.yotakon.pes2013;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The files of the Brazil disc, and how they reach the game folder from an ISO or a folder. */
final class GameData {
  static final int MEDIA_ID = 0x5B68C6D5;

  // Every file of the disc outside $SystemUpdate. Only these are ever moved.
  static final String[] FILES = ("default.xex dt00_b.img dt00_m.img dt01.img dt02.img dt03.img "
      + "dt04.img dt05_b.img dt05_m.img dt06.img dt07.img dt08.img dt09.img dt0a.img dt0b.img "
      + "dt0c.img dt0d.img dt0e.img dt0f.img dt10.img dt11.img nxeart pes12ci.sfd pes13cl_a.sfd "
      + "pes13cl_b.sfd pes13cl_c.sfd pes13el_a.sfd pes13el_b.sfd pes13el_c.sfd pes13lb_a.sfd "
      + "pes13pv.sfd pes13sc_a.sfd pes13st.sfd pes_topBG_E_1.sfd pes_topBG_E_2.sfd "
      + "su2008d200_00000000").split(" ");

  private GameData() {}

  /** The disc files that {@code folder} lacks. */
  static List<String> missing(File folder) {
    List<String> names = new ArrayList<>();
    for (String name : FILES) {
      if (!new File(folder, name).isFile()) {
        names.add(name);
      }
    }
    return names;
  }

  /** The media ID in the execution info of the XEX2 header that starts at {@code base}, or 0. */
  private static int mediaId(RandomAccessFile file, long base) throws IOException {
    file.seek(base + 0x14);
    int headers = file.readInt();
    for (int i = 0; i < headers && i < 64; i++) {
      file.seek(base + 0x18 + 8 * i);
      if (file.readInt() == 0x00040006) {
        file.seek(base + Integer.toUnsignedLong(file.readInt()));
        return file.readInt();
      }
    }
    return 0;
  }

  static int mediaId(File xex) {
    try (RandomAccessFile file = new RandomAccessFile(xex, "r")) {
      return mediaId(file, 0);
    } catch (IOException e) {
      return 0;
    }
  }

  /** Extracts the disc files of {@code image} into {@code target}. The image stays. */
  static void fromIso(File image, File target, Stfs.Progress progress) throws IOException {
    List<String> wanted = Arrays.asList(FILES);
    List<Xiso.Entry> files = new ArrayList<>();
    long total = 0;
    Xiso.Entry xex = null;
    for (Xiso.Entry entry : Xiso.list(image)) {
      if (wanted.contains(entry.path)) {
        files.add(entry);
        total += entry.length;
        if (entry.path.equals("default.xex")) {
          xex = entry;
        }
      }
    }
    if (xex == null) {
      throw new IOException("la ISO no es un disco de Xbox 360 con el juego");
    }
    try (RandomAccessFile in = new RandomAccessFile(image, "r")) {
      if (mediaId(in, xex.offset) != MEDIA_ID) {
        throw new IOException("la ISO no es la de Brasil (media ID 5B68C6D5)");
      }
    }
    if (files.size() != FILES.length) {
      throw new IOException("a la ISO le faltan archivos");
    }
    if (!target.isDirectory() && !target.mkdirs()) {
      throw new IOException("no se pudo crear " + target);
    }
    if (target.getUsableSpace() < total) {
      throw new IOException("faltan " + ((total - target.getUsableSpace()) >> 20) + " MB libres");
    }
    // Extracted aside first, so a failure never leaves half a file in the game folder.
    File work = new File(target, "iso_tmp");
    try {
      Xiso.extract(image, files, work, progress);
      for (String name : FILES) {
        move(new File(work, name), new File(target, name));
      }
    } finally {
      File[] left = work.listFiles();
      if (left != null) {
        for (File file : left) {
          file.delete();
        }
      }
      work.delete();
    }
  }

  /** Moves the disc files of {@code source} into {@code target}; other files stay. */
  static void fromFolder(File source, File target, Stfs.Progress progress) throws IOException {
    if (mediaId(new File(source, "default.xex")) != MEDIA_ID) {
      throw new IOException("default.xex no es el de Brasil (media ID 5B68C6D5)");
    }
    List<String> lacking = missing(source);
    if (!lacking.isEmpty()) {
      throw new IOException("a la carpeta le faltan " + lacking.size() + " archivos, como "
          + lacking.get(0));
    }
    if (!target.isDirectory() && !target.mkdirs()) {
      throw new IOException("no se pudo crear " + target);
    }
    if (source.getCanonicalFile().equals(target.getCanonicalFile())) {
      return;
    }
    // default.xex goes last: it is what says the folder holds the game.
    for (int i = 1; i <= FILES.length; i++) {
      String name = FILES[i % FILES.length];
      move(new File(source, name), new File(target, name));
      progress.at(i, FILES.length);
    }
    File update = new File(source, "default.xexp");
    if (update.isFile()) {
      move(update, new File(target, "default.xexp"));
    }
  }

  // Renames, or across volumes copies and then deletes the original.
  private static void move(File from, File to) throws IOException {
    if (from.renameTo(to)) {
      return;
    }
    File part = new File(to.getPath() + ".part");
    try (InputStream in = new FileInputStream(from)) {
      write(in, part);
    }
    if (part.length() != from.length() || !part.renameTo(to)) {
      part.delete();
      throw new IOException("no se pudo mover " + from.getName());
    }
    from.delete();
  }

  static void write(InputStream in, File to) throws IOException {
    try (OutputStream out = new FileOutputStream(to)) {
      byte[] buffer = new byte[1 << 20];
      for (int count; (count = in.read(buffer)) > 0; ) {
        out.write(buffer, 0, count);
      }
    }
  }
}
