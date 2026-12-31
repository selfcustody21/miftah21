#!/usr/bin/env python3
# Copyright (C) 2026 SelfCustody21
# SPDX-License-Identifier: GPL-3.0-only
"""Compares two APK files without their signatures: python3 compare-apk.py mine.apk theirs.apk

Needs only Python 3. It reads the two files and changes nothing.
"""
import hashlib
import struct
import sys
import zipfile

MAGIC = b"APK Sig Block 42"


def parts(path):
    """All bytes before the signature, and all bytes after it."""
    data = open(path, "rb").read()
    end = data.rfind(b"PK\x05\x06")
    if end < 0:
        sys.exit(f"{path} is not an APK file.")
    files_end = list_start = struct.unpack("<I", data[end + 16:end + 20])[0]
    if data[list_start - 16:list_start] == MAGIC:
        size = struct.unpack("<Q", data[list_start - 24:list_start - 16])[0]
        files_end = list_start - size - 8
    # The place of the list is left out: the signature moves it.
    return data[:files_end], data[list_start:end + 16] + data[end + 20:]


def contents(path):
    with zipfile.ZipFile(path) as apk:
        return [(entry.filename, hashlib.sha256(apk.read(entry)).hexdigest()) for entry in apk.infolist()]


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    mine, theirs = sys.argv[1:]
    a, b = contents(mine), contents(theirs)
    different = sorted({name for name, _ in set(a) ^ set(b)})
    for name in different:
        print("different:", name)
    (a_files, a_list), (b_files, b_list) = parts(mine), parts(theirs)
    # Signing can add empty bytes (zeros) before the signature.
    short, long = sorted((a_files, b_files), key=len)
    same_bytes = long.startswith(short) and not any(long[len(short):]) and a_list == b_list
    if a == b and same_bytes:
        print(f"THE SAME: all {len(a)} files and every other byte, except the signature.")
        return 0
    print(f"NOT THE SAME: {len(different)} of {len(a)} files are different." if different else "NOT THE SAME: the files are the same, but not every byte around them.")
    return 1


if __name__ == "__main__":
    sys.exit(main())
