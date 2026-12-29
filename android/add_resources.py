"""Makes rexglue_add_android_apk also link the compiled resources named by PES_RES."""
import pathlib
import sys

path = pathlib.Path(sys.argv[1])
text = path.read_text()
if "PES_RES" not in text:
    mark = '-o "${out}/unaligned.apk"\n'
    if text.count(mark) != 1:
        sys.exit("aapt2 link command not found in " + str(path))
    path.write_text(text.replace(mark, '-o "${out}/unaligned.apk" ${PES_RES}\n'))
