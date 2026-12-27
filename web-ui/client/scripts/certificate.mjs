// Makes a certificate for `localhost` that nothing trusts until it is told to. The JDK that builds this project makes it.
import {execFileSync} from 'node:child_process';
import {mkdtempSync, readFileSync, rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import path from 'node:path';

/** Gives what a TLS server of Node needs, and the certificate for those who are to trust it. */
export function makeCertificate() {
  const directory = mkdtempSync(path.join(tmpdir(), 'certificate-'));
  try {
    const file = path.join(directory, 'key.p12');
    const passphrase = 'for-the-test';
    const keytool = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', 'keytool') : 'keytool';
    const store = ['-alias', 'server', '-keystore', file, '-storepass', passphrase];
    execFileSync(keytool, ['-genkeypair', '-keyalg', 'EC', '-dname', 'CN=localhost', '-ext', 'san=dns:localhost',
      '-storetype', 'PKCS12', ...store], {stdio: 'pipe'});
    const ca = execFileSync(keytool, ['-exportcert', '-rfc', ...store], {stdio: 'pipe', encoding: 'utf8'});
    return {pfx: readFileSync(file), passphrase, ca};
  } finally {
    rmSync(directory, {recursive: true, force: true});
  }
}
