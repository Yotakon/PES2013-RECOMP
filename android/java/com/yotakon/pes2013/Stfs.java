package com.yotakon.pes2013;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;

/**
 * Extracts an Xbox 360 STFS content package (the Data Packs), following the layout read by
 * ReXGlue's src/filesystem/stfs.cpp. Only read-only format packages, as the Marketplace ships them.
 */
final class Stfs {
  static final int TITLE_ID = 0x4B4E084C;
  static final int MARKETPLACE_CONTENT = 2;

  private static final int BLOCK = 0x1000;
  private static final int PER_LEVEL = 170;
  private static final int PER_LEVEL1 = 28900;
  private static final int END_OF_CHAIN = 0xFFFFFF;

  /** Extracted bytes so far and the package's total, for a progress bar. */
  interface Progress {
    void at(long done, long total);
  }

  private static final class Entry {
    String name;
    boolean directory;
    int parent;
    int start;
    long length;
  }

  /** True when the file is a Marketplace package of PES 2013. */
  static boolean isDataPack(File file) {
    try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
      if (in.length() < 0xA000) {
        return false;
      }
      int magic = in.readInt();
      // "LIVE", "PIRS" or "CON ".
      if (magic != 0x4C495645 && magic != 0x50495253 && magic != 0x434F4E20) {
        return false;
      }
      in.seek(0x344);
      int type = in.readInt();
      in.seek(0x360);
      return type == MARKETPLACE_CONTENT && in.readInt() == TITLE_ID;
    } catch (IOException e) {
      return false;
    }
  }

  /** True when the file is a PES 2013 title update package. */
  static boolean isTitleUpdate(File file) {
    try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
      if (in.length() < 0xA000 || in.readInt() != 0x4C495645) {
        return false;
      }
      in.seek(0x344);
      int type = in.readInt();
      in.seek(0x360);
      return type == 0x000B0000 && in.readInt() == TITLE_ID;
    } catch (IOException e) {
      return false;
    }
  }

  /** Writes every file of the package under {@code target}. */
  static void extract(File file, File target, Progress progress) throws IOException {
    try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
      in.seek(0x340);
      long dataStart = ((in.readInt() & 0xFFFFFFFFL) + BLOCK - 1) / BLOCK * BLOCK;
      byte[] descriptor = new byte[0x24];
      in.seek(0x379);
      in.readFully(descriptor);
      in.seek(0x3A9);
      int volumeType = in.readInt();
      if (volumeType != 0 || (descriptor[2] & 1) == 0) {
        throw new IOException("unsupported package format");
      }
      int tableBlocks = (descriptor[3] & 0xFF) | (descriptor[4] & 0xFF) << 8;
      int tableBlock = le24(descriptor, 5);

      List<Entry> entries = new ArrayList<>();
      byte[] block = new byte[BLOCK];
      for (int n = 0; n < tableBlocks && tableBlock != END_OF_CHAIN; n++) {
        in.seek(offsetOf(dataStart, tableBlock));
        in.readFully(block);
        for (int at = 0; at < BLOCK && block[at] != 0; at += 0x40) {
          Entry entry = new Entry();
          int flags = block[at + 0x28] & 0xFF;
          int nameLength = Math.min(flags & 0x3F, 40);
          entry.name = new String(block, at, nameLength, "ISO-8859-1");
          entry.directory = (flags & 0x80) != 0;
          entry.start = le24(block, at + 0x2F);
          int parent = (block[at + 0x32] & 0xFF) << 8 | (block[at + 0x33] & 0xFF);
          entry.parent = parent == 0xFFFF ? -1 : parent;
          entry.length = ((block[at + 0x34] & 0xFFL) << 24) | ((block[at + 0x35] & 0xFF) << 16)
              | ((block[at + 0x36] & 0xFF) << 8) | (block[at + 0x37] & 0xFF);
          if (entry.name.isEmpty() || entry.name.equals(".") || entry.name.equals("..")
              || entry.name.contains("/") || entry.name.contains("\\")
              || entry.parent >= entries.size()) {
            throw new IOException("damaged file table");
          }
          entries.add(entry);
        }
        tableBlock = nextBlock(in, dataStart, tableBlock);
      }

      long total = 0;
      for (Entry entry : entries) {
        total += entry.directory ? 0 : entry.length;
      }
      long done = 0;
      for (Entry entry : entries) {
        File out = new File(target, pathOf(entries, entry));
        if (entry.directory) {
          if (!out.isDirectory() && !out.mkdirs()) {
            throw new IOException("cannot create " + out);
          }
          continue;
        }
        File parent = out.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) {
          throw new IOException("cannot create " + parent);
        }
        try (OutputStream stream = new FileOutputStream(out)) {
          int current = entry.start;
          long remaining = entry.length;
          while (remaining > 0) {
            if (current == END_OF_CHAIN) {
              throw new IOException("truncated file " + entry.name);
            }
            int length = (int) Math.min(BLOCK, remaining);
            in.seek(offsetOf(dataStart, current));
            in.readFully(block, 0, length);
            stream.write(block, 0, length);
            remaining -= length;
            done += length;
            if (progress != null && ((done & 0xFFFFF) == 0 || done == total)) {
              progress.at(done, total);
            }
            current = nextBlock(in, dataStart, current);
          }
        }
      }
    }
  }

  private static String pathOf(List<Entry> entries, Entry entry) {
    String path = entry.name;
    while (entry.parent >= 0) {
      entry = entries.get(entry.parent);
      path = entry.name + "/" + path;
    }
    return path;
  }

  private static int le24(byte[] data, int at) {
    return (data[at] & 0xFF) | (data[at + 1] & 0xFF) << 8 | (data[at + 2] & 0xFF) << 16;
  }

  /** File offset of a data block, skipping the hash tables placed between them. */
  private static long offsetOf(long dataStart, long index) {
    long base = PER_LEVEL;
    long block = index;
    for (int level = 0; level < 3; level++) {
      block += (index + base) / base;
      if (index < base) {
        break;
      }
      base *= PER_LEVEL;
    }
    return dataStart + (block << 12);
  }

  /** The block after {@code index} in its chain, read from its level 0 hash table. */
  private static int nextBlock(RandomAccessFile in, long dataStart, int index) throws IOException {
    long table = 0;
    if (index >= PER_LEVEL) {
      table = (long) (index / PER_LEVEL) * (PER_LEVEL + 1) + (index / PER_LEVEL1) + 1;
      if (index >= PER_LEVEL1) {
        table += 1;
      }
    }
    // A hash entry is a SHA-1 (20 bytes) and a big endian word with the next block.
    in.seek(dataStart + (table << 12) + (index % PER_LEVEL) * 0x18L + 0x14);
    return in.readInt() & 0xFFFFFF;
  }
}
