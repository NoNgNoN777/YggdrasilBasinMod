import zipfile, sys, re, io
def classes(jar):
    z = zipfile.ZipFile(jar)
    for n in z.namelist():
        yield z, n
jar, pat = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(jar)
for n in z.namelist():
    if re.search(pat, n) and n.endswith('.class'):
        data = z.read(n)
        s = [m.decode('latin1') for m in re.findall(rb'[\x20-\x7e]{4,}', data)]
        keep = [x for x in s if any(k in x for k in ('method', 'target', 'INVOKE', 'Redirect', 'Inject', 'Wrap', 'Ljava', 'Lnet/minecraft', 'generate', 'retainAll', 'tryGenerate', 'apply', 'Mixin', 'At'))]
        print('==', n); print('  ' + '\n  '.join(dict.fromkeys(keep)))
