import sys
import shutil
import zipfile
import os

if len(sys.argv) != 4:
    print("usage: adddex.py <base.apk> <classes.dex> <out.apk>")
    sys.exit(1)

base, dex, out = sys.argv[1], sys.argv[2], sys.argv[3]
shutil.copyfile(base, out)
with zipfile.ZipFile(out, "a", zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
print("ok", os.path.getsize(out))
