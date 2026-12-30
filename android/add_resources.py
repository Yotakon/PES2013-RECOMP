"""Makes rexglue_add_android_apk also link the resources named by PES_RES and compile PES_JAVA."""
import pathlib
import sys

path = pathlib.Path(sys.argv[1])
text = path.read_text()
if "PES_RES" not in text:
    mark = '-o "${out}/unaligned.apk"\n'
    if text.count(mark) != 1:
        sys.exit("aapt2 link command not found in " + str(path))
    path.write_text(text.replace(mark, '-o "${out}/unaligned.apk" ${PES_RES}\n'))

text = path.read_text()
if "PES_JAVA" not in text:
    for old, new in (
        ('        "${_rexglue_android_activity}"\n', '        "${_rexglue_android_activity}" ${PES_JAVA}\n'),
        ('DEPENDS "${_rexglue_android_activity}" "${sdl_jar}"', 'DEPENDS "${_rexglue_android_activity}" ${PES_JAVA} "${sdl_jar}"'),
    ):
        if text.count(old) != 1:
            sys.exit("javac command not found in " + str(path))
        text = text.replace(old, new)
    path.write_text(text)
