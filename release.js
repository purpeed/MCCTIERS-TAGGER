// Publishes a new Amethyst Launcher version: asks for the version + change list, saves package.json, commits and pushes.
// GitHub then builds the installer and publishes it (see .github/workflows/release.yml). Started by github-update.bat.
const fs = require('fs'), path = require('path'), os = require('os'), cp = require('child_process'), readline = require('readline');
const root = __dirname, pkgPath = path.join(root, 'package.json');
const git = (args, opts = {}) => cp.spawnSync('git', args, { cwd: root, encoding: 'utf8', ...opts });
const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
// line queue: works the same when typing in a console and when input is piped
const queue = [], waiting = [];
rl.on('line', l => waiting.length ? waiting.shift()(l) : queue.push(l));
rl.on('close', () => waiting.splice(0).forEach(w => w('')));
const ask = q => new Promise(r => { rl.setPrompt(q); rl.prompt(); queue.length ? r(queue.shift().replace(/\r/g, '').trim()) : waiting.push(l => r(l.replace(/\r/g, '').trim())); });
const fail = m => { console.error('\n[!] ' + m); rl.close(); process.exit(1); };

(async () => {
  if (!fs.existsSync(path.join(root, '.git'))) fail('This folder is not a git repository. Keep this file in your project folder.');
  const pkg = JSON.parse(fs.readFileSync(pkgPath, 'utf8')), cur = pkg.version;
  console.log('\n === Amethyst Launcher: publish a version ===\n');
  console.log(' Version in package.json: ' + cur);
  console.log(' Press Enter to publish ' + cur + ' (use this for the first release), or type any version you want, like 1.0.1 or 1.2.0.');
  console.log(' Publishing a version that already exists replaces that release.\n');

  let ver = await ask(' Version [' + cur + ']: ');
  if (ver.toLowerCase().startsWith('v')) ver = ver.slice(1);
  if (!ver) ver = cur;
  if (!/^\d+\.\d+\.\d+$/.test(ver)) fail('The version must look like 1.0.0 (three numbers separated by dots).');

  console.log('\n What changed? Type ONE change per line and press Enter. Press Enter on an empty line when done.\n');
  const changes = [];
  for (;;) { const l = await ask('   - '); if (!l) break; changes.push('- ' + l); }
  if (!changes.length) changes.push('- Small improvements and fixes');

  // commit message: first line = version, blank line, then the change list (the workflow uses everything after the blank line as release notes)
  const msgFile = path.join(os.tmpdir(), 'amethyst-commit-' + Date.now() + '.txt');
  fs.writeFileSync(msgFile, 'v' + ver + '\n\n' + changes.join('\n') + '\n');

  if (ver !== cur) { pkg.version = ver; fs.writeFileSync(pkgPath, JSON.stringify(pkg, null, 2) + '\n'); }

  console.log('\n Saving and uploading version ' + ver + ' ...');
  let r = git(['add', '-A'], { stdio: 'inherit' });
  if (r.status !== 0) fail('git add failed. Scroll up to see why.');
  r = git(['commit', '--allow-empty', '-q', '-F', msgFile], { stdio: 'inherit' });
  if (r.status !== 0) fail('Saving the changes failed. If git says "Please tell me who you are", run:\n    git config --global user.name "YourName"\n    git config --global user.email "you@example.com"\nthen start this again.');
  fs.rmSync(msgFile, { force: true });

  const branch = (git(['rev-parse', '--abbrev-ref', 'HEAD']).stdout || 'main').trim();
  r = git(['push', '-u', 'origin', branch], { stdio: 'inherit' });
  if (r.status !== 0) fail('Upload failed. Your changes are saved locally.\n    If GitHub says the remote has changes you do not have, run:  git pull --rebase origin ' + branch + '  and start this again.\n    If it asks you to sign in, sign in with the GitHub account that owns the repository.');

  console.log('\n Done! Version ' + ver + ' was uploaded. GitHub is building it now (about 3 to 8 minutes).');
  console.log(' When the build turns green, the installer is on the Releases page:');
  console.log('   https://github.com/purpeed/Amethyst-Launcher-Source/actions');
  console.log('   https://github.com/purpeed/Amethyst-Launcher-Releases/releases');
  if (process.platform === 'win32') {
    const a = await ask('\n Open both pages now? (Y/N) ');
    if (/^y/i.test(a)) for (const u of ['https://github.com/purpeed/Amethyst-Launcher-Source/actions', 'https://github.com/purpeed/Amethyst-Launcher-Releases/releases']) cp.spawn('cmd', ['/c', 'start', '', u], { detached: true, stdio: 'ignore' }).unref();
  }
  rl.close();
})().catch(e => fail(e && e.message || String(e)));
