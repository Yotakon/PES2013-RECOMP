package com.yotakon.pes2013;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Extracts an Xbox 360 disc image (GDFX), following the layout read by ReXGlue's
 * src/filesystem/gdfx.cpp. The console's system update folder is left out.
 */
final class Xiso {
  private static final int SECTOR = 2048;
  private static final long[] GAME_OFFSETS = {0L, 0xFB20L, 0x20600L, 0x2080000L, 0xFD90000L};
  private static final byte[] MAGIC = "MICROSOFT*XBOX*MEDIA".getBytes(StandardCharsets.US_ASCII);
  private static final int DIRECTORY = 0x10;

  /** A file of the disc, with its path under the root. */
  static final class Entry {
    final String path;
    final long offset;
    final long length;

    Entry(String path, long offset, long length) {
      this.path = path;
      this.offset = offset;
      this.length = length;
    }
  }

  private Xiso() {}

  /** The offset of the game partition, or -1 when the file is not an Xbox 360 disc image. */
  private static long gameOffset(RandomAccessFile in) throws IOException {
    byte[] found = new byte[MAGIC.length];
    for (long offset : GAME_OFFSETS) {
      long volume = offset + 32L * SECTOR;
      if (volume + SECTOR > in.length()) {
        continue;
      }
      in.seek(volume);
      in.readFully(found);
      if (java.util.Arrays.equals(found, MAGIC)) {
        return offset;
      }
    }
    return -1;
  }

  /** The files of the image, or an empty list when it is not a disc image. */
  static List<Entry> list(File image) throws IOException {
    List<Entry> files = new ArrayList<>();
    try (RandomAccessFile in = new RandomAccessFile(image, "r")) {
      long game = gameOffset(in);
      if (game < 0) {
        return files;
      }
      in.seek(game + 32L * SECTOR + 20);
      long rootSector = le32(in);
      long rootSize = le32(in);
      // Each directory is a binary tree of entries: {table offset, table size, path}.
      ArrayDeque<Object[]> tables = new ArrayDeque<>();
      tables.add(new Object[] {game + rootSector * SECTOR, rootSize, ""});
      while (!tables.isEmpty()) {
        Object[] table = tables.pop();
        readTable(in, game, (Long) table[0], (Long) table[1], (String) table[2], tables, files);
      }
    }
    return files;
  }

  private static void readTable(RandomAccessFile in, long game, long start, long size,
      String folder, ArrayDeque<Object[]> tables, List<Entry> files) throws IOException {
    if (size <= 0 || size > 32 << 20) {
      throw new IOException("bad directory table");
    }
    byte[] data = new byte[(int) size];
    in.seek(start);
    in.readFully(data);
    ArrayDeque<Integer> ordinals = new ArrayDeque<>();
    Set<Integer> seen = new HashSet<>();
    ordinals.add(0);
    while (!ordinals.isEmpty()) {
      int ordinal = ordinals.pop();
      int at = ordinal * 4;
      if (!seen.add(ordinal) || at + 14 > data.length) {
        throw new IOException("bad directory entry");
      }
      int left = le16(data, at);
      int right = le16(data, at + 2);
      long sector = le32(data, at + 4);
      long length = le32(data, at + 8);
      int attributes = data[at + 12] & 0xFF;
      int nameLength = data[at + 13] & 0xFF;
      if (at + 14 + nameLength > data.length) {
        throw new IOException("bad directory name");
      }
      String name = new String(data, at + 14, nameLength, StandardCharsets.ISO_8859_1);
      if (name.isEmpty() || name.equals(".") || name.equals("..") || name.indexOf('/') >= 0
          || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0) {
        throw new IOException("bad file name");
      }
      if (left != 0) {
        ordinals.add(left);
      }
      if (right != 0) {
        ordinals.add(right);
      }
      long offset = game + sector * SECTOR;
      if ((attributes & DIRECTORY) == 0) {
        files.add(new Entry(folder + name, offset, length));
      } else if (length > 0 && !name.equalsIgnoreCase("$SystemUpdate")) {
        tables.add(new Object[] {offset, length, folder + name + "/"});
      }
    }
  }

  /** Writes the files under {@code target}. */
  static void extract(File image, List<Entry> files, File target, Stfs.Progress progress)
      throws IOException {
    long total = 0;
    for (Entry file : files) {
      total += file.length;
    }
    long done = 0;
    byte[] buffer = new byte[1 << 20];
    try (RandomAccessFile in = new RandomAccessFile(image, "r")) {
      for (Entry file : files) {
        File out = new File(target, file.path);
        File parent = out.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) {
          throw new IOException("cannot create " + parent);
        }
        in.seek(file.offset);
        try (OutputStream stream = new FileOutputStream(out)) {
          for (long left = file.length; left > 0; ) {
            int count = (int) Math.min(left, buffer.length);
            in.readFully(buffer, 0, count);
            stream.write(buffer, 0, count);
            left -= count;
            done += count;
            progress.at(done, total);
          }
        }
      }
    }
  }

  private static int le16(byte[] data, int at) {
    return (data[at] & 0xFF) | (data[at + 1] & 0xFF) << 8;
  }

  private static long le32(byte[] data, int at) {
    return (le16(data, at) | (long) le16(data, at + 2) << 16);
  }

  private static long le32(RandomAccessFile in) throws IOException {
    return Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
  }
}
