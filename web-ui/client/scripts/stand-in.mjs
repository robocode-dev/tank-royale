// Stands in for the Swing client while the web client is developed: it serves `dist` and answers in the same way.
//
//   node scripts/stand-in.mjs [port] [server address]
import {createServer} from 'node:http';
import {readFile} from 'node:fs/promises';
import {fileURLToPath} from 'node:url';
import path from 'node:path';

const TYPES = {'.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.woff2': 'font/woff2', '.mp3': 'audio/mpeg'};
const KEY = 'key-for-development';

/** Resolves to the address to open, and functions that act as the player in the Swing client. */
export async function standIn(server, port = 0) {
  const root = fileURLToPath(new URL('../dist/', import.meta.url));
  const pages = new Map();
  let nextPage = 1;
  let showing;
  const tell = (page, message) => pages.get(page)?.write(`${JSON.stringify(message)}\n`);
  const show = page => {
    if (showing !== page) {
      tell(showing, {type: 'rest'});
      pages.get(showing)?.end();
    }
    showing = page;
  };

  const http = createServer(async (request, response) => {
    const url = new URL(request.url, 'http://localhost');
    if (['/session', '/show'].includes(url.pathname) && request.headers.authorization !== `Bearer ${KEY}`) {
      response.writeHead(403).end();
    } else if (url.pathname === '/session') {
      const page = nextPage++;
      pages.set(page, response);
      response.writeHead(200, {'Content-Type': 'application/x-ndjson'});
      tell(page, {type: 'hello', page, server});
      const heartbeat = setInterval(() => response.write('\n'), 1000);
      response.on('close', () => {
        clearInterval(heartbeat);
        pages.delete(page);
        if (showing === page) showing = undefined;
      });
    } else if (url.pathname === '/show') {
      show(Number(url.searchParams.get('page')));
      response.writeHead(204).end();
    } else {
      const file = path.join(root, url.pathname === '/' ? 'index.html' : url.pathname);
      const content = file.startsWith(root) && await readFile(file).catch(() => undefined);
      response.writeHead(content ? 200 : 404, {'Content-Type': TYPES[path.extname(file)] ?? 'text/plain'});
      response.end(content || '');
    }
  });
  await new Promise(resolve => http.listen(port, '127.0.0.1', resolve));
  return {
    address: `http://127.0.0.1:${http.address().port}/#${KEY}`,
    showInSwing: () => show(undefined),
    isPageShowing: () => showing !== undefined,
    close: () => {
      http.close();
      http.closeAllConnections();
    },
  };
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const [port = '7700', url = 'ws://localhost:7699'] = process.argv.slice(2);
  console.log((await standIn({url}, Number(port))).address);
}
