// Builds dist/AmethystLauncher-win32-x64 (run AmethystLauncher.exe inside it).
// No packager tool: it copies Electron's own runtime from node_modules and puts the app into resources/app.
const fs = require('fs'), path = require('path'), cp = require('child_process');
const root = __dirname, outDir = path.join(root, 'dist', 'AmethystLauncher-win32-x64');
const electronPkg = path.join(root, 'node_modules', 'electron'), electronDist = path.join(electronPkg, 'dist');
const log = m => console.log('[build] ' + m);

// Electron's own postinstall is skipped by newer npm (the "install-scripts" warning), so we fetch the runtime ourselves, with visible progress.
async function getRuntime() {
  if (fs.existsSync(path.join(electronDist, 'electron.exe'))) return electronDist;
  if (process.env.ELECTRON_SKIP_BINARY_DOWNLOAD) log('Note: ELECTRON_SKIP_BINARY_DOWNLOAD is set on this PC (that is why npm did not download it); ignoring it.');
  const ver = require(path.join(electronPkg, 'package.json')).version, name = `electron-v${ver}-win32-x64`;
  const cache = path.join(root, 'dist', '.cache'), zip = path.join(cache, name + '.zip'), ex = path.join(cache, name);
  if (fs.existsSync(path.join(ex, 'electron.exe'))) return ex;
  fs.mkdirSync(cache, { recursive: true });
  if (!fs.existsSync(zip)) {
    const base = (process.env.ELECTRON_MIRROR || 'https://github.com/electron/electron/releases/download/').replace(/\/?$/, '/'), url = `${base}v${ver}/${name}.zip`;
    log('Downloading Electron ' + ver + ' (about 110 MB, one time)...\n        ' + url);
    const res = await fetch(url);
    if (!res.ok) throw new Error(`Download failed: HTTP ${res.status} for ${url}`);
    const total = +res.headers.get('content-length') || 0, tmp = zip + '.part', ws = fs.createWriteStream(tmp);
    let got = 0, shown = 0;
    for await (const chunk of res.body) {
      if (!ws.write(chunk)) await new Promise(r => ws.once('drain', r));
      got += chunk.length;
      if (Date.now() - shown > 500) { shown = Date.now(); process.stdout.write(`\r        ${(got / 1048576).toFixed(1)} MB${total ? ' / ' + (total / 1048576).toFixed(1) + ' MB (' + Math.round(got / total * 100) + '%)' : ''}   `); }
    }
    await new Promise((r, j) => ws.end(e => e ? j(e) : r()));
    process.stdout.write('\n');
    fs.renameSync(tmp, zip);
  }
  log('Extracting...');
  fs.rmSync(ex, { recursive: true, force: true }); fs.mkdirSync(ex, { recursive: true });
  const tries = [['tar', ['-xf', zip, '-C', ex]], ['powershell', ['-NoProfile', '-Command', `Expand-Archive -LiteralPath '${zip}' -DestinationPath '${ex}' -Force`]], ['unzip', ['-q', zip, '-d', ex]]];
  for (const [cmd, args] of tries) { const r = cp.spawnSync(cmd, args, { stdio: 'inherit' }); if (r.status === 0 && fs.existsSync(path.join(ex, 'electron.exe'))) return ex; }
  fs.rmSync(zip, { force: true });
  throw new Error('Could not extract ' + zip + ' (the download may be corrupt, run build.bat again).');
}

// Writes amethyst.ico into the exe's icon group. resedit is pure JavaScript (no helper exe, nothing for antivirus to block); rcedit is the fallback.
async function setExeIcon(exe) {
  const ico = path.join(root, 'amethyst.ico'), errs = [];
  try {
    const R = await import('resedit'), E = R.NtExecutable ? R : R.default;
    const ne = E.NtExecutable.from(fs.readFileSync(exe), { ignoreCert: true }), res = E.NtExecutableResource.from(ne);
    const icons = E.Data.IconFile.from(fs.readFileSync(ico)).icons.map(i => i.data), groups = E.Resource.IconGroupEntry.fromEntries(res.entries);
    for (const g of groups.length ? groups : [{ id: 1, lang: 1033 }]) E.Resource.IconGroupEntry.replaceIconsForResource(res.entries, g.id, g.lang, icons);
    res.outputResource(ne); fs.writeFileSync(exe, Buffer.from(ne.generate()));
    const back = E.NtExecutableResource.from(E.NtExecutable.from(fs.readFileSync(exe), { ignoreCert: true }));   // read it back to be sure
    if (!E.Resource.IconGroupEntry.fromEntries(back.entries).length) throw new Error('icon group missing after write');
    return 'resedit (' + icons.length + ' sizes)';
  } catch (e) { errs.push('resedit: ' + (e && e.message || e)); }
  try {
    const m = require('rcedit'), rcedit = m.rcedit || m.default || m;
    await rcedit(exe, { icon: ico }); return 'rcedit';
  } catch (e) { errs.push('rcedit: ' + (e && e.message || e)); }
  throw new Error(errs.join(' | '));
}

// Removes the previous build. Windows refuses (EPERM) while something still has a file inside it open: a launcher that is still running,
// an Explorer window on that folder, or antivirus scanning it. So: close a running launcher, retry, and if it is STILL locked move the folder aside.
const sleep = ms => Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
function clearOut() {
  const dist = path.dirname(outDir);
  for (const n of fs.existsSync(dist) ? fs.readdirSync(dist) : []) if (n.startsWith('AmethystLauncher-win32-x64.old-')) fs.rmSync(path.join(dist, n), { recursive: true, force: true });   // leftovers of an earlier locked build
  if (!fs.existsSync(outDir)) return;
  if (process.platform === 'win32') {
    const r = cp.spawnSync('taskkill', ['/F', '/T', '/IM', 'AmethystLauncher.exe'], { encoding: 'utf8' });
    if (r.status === 0) { log('Closed a running AmethystLauncher.exe so the old build can be replaced.'); sleep(1500); }
  }
  try { fs.rmSync(outDir, { recursive: true, force: true, maxRetries: 10, retryDelay: 500 }); return; }
  catch (e) { log('Old build is locked (' + (e.code || e.message) + '), moving it aside...'); }
  try {
    fs.renameSync(outDir, outDir + '.old-' + Date.now());
    try { fs.rmSync(path.join(dist, fs.readdirSync(dist).find(n => n.includes('.old-'))), { recursive: true, force: true }); } catch {}   // delete it right away if possible, otherwise next build does
    return;
  } catch {}
  throw new Error('The previous build in\n        ' + outDir + '\n        is in use by another program, so it cannot be replaced.\n        Close AmethystLauncher (check the tray and Task Manager), close any Explorer window showing that folder,\n        then run build.bat again. If it keeps happening, pause your antivirus for the folder or restart the PC.');
}

(async () => {
  if (process.platform !== 'win32') log('Note: you are not on Windows, the result will only run on Windows.');

  const runtime = await getRuntime();

  clearOut();

  log('Copying Electron runtime...');
  fs.mkdirSync(path.dirname(outDir), { recursive: true });
  fs.cpSync(runtime, outDir, { recursive: true });
  const exe = path.join(outDir, 'AmethystLauncher.exe');
  fs.renameSync(path.join(outDir, 'electron.exe'), exe);

  log('Copying the launcher...');
  const skip = new Set(['node_modules', 'dist', '.git', 'build', 'build.bat', 'build.js', 'make-installer.js', 'make-installer.bat', 'package-lock.json', 'release.js', 'github-update.bat', '.github', '.gitignore']);
  const app = path.join(outDir, 'resources', 'app');
  fs.mkdirSync(app, { recursive: true });
  for (const n of fs.readdirSync(root)) if (!skip.has(n) && !/\.zip$/i.test(n)) fs.cpSync(path.join(root, n), path.join(app, n), { recursive: true });   // entry by entry: dist lives inside the project folder

  try { log('Exe icon applied with ' + await setExeIcon(exe)); }
  catch (e) { console.error('\n[build] WARNING: the icon could not be written into the .exe (' + (e && e.message || e) + ').\n        The launcher window and taskbar still use amethyst.ico from inside the app; only the file icon in Explorer stays default.\n'); }

  if (!fs.existsSync(exe) || !fs.existsSync(path.join(app, 'main.js'))) throw new Error('Output looks incomplete.');
  log('Created: ' + outDir);
})().catch(e => { console.error('\n[build] ERROR: ' + (e && e.stack || e)); process.exit(1); });
