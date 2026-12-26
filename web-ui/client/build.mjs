// Builds the web client to static files in `dist`, which are packed in the GUI jar.
import {copyFileSync, cpSync, mkdirSync, rmSync, statSync} from 'node:fs';
import {build} from 'esbuild';

rmSync('dist', {recursive: true, force: true});
mkdirSync('dist/licenses', {recursive: true});

const result = await build({
  entryPoints: ['src/app.ts', 'src/app.css'],
  outdir: 'dist',
  bundle: true,
  minify: true,
  format: 'esm',
  target: ['es2022'],
  loader: {'.woff2': 'file'},
  assetNames: 'fonts/[name]',
  logLevel: 'warning',
  metafile: true,
});
copyFileSync('src/index.html', 'dist/index.html');
cpSync('../sounds', 'dist/sounds', {recursive: true});
copyFileSync('node_modules/three/LICENSE', 'dist/licenses/three.txt');
copyFileSync('node_modules/@fontsource-variable/saira/LICENSE', 'dist/licenses/saira.txt');

const size = Object.keys(result.metafile.outputs).reduce((sum, file) => sum + statSync(file).size, 0);
console.log(`dist: ${Math.round(size / 1024)} kB without sounds`);
