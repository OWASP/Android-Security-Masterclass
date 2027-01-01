import {execFileSync} from 'node:child_process';
import {fileURLToPath} from 'node:url';
execFileSync(process.execPath,[fileURLToPath(new URL('bundle.mjs',import.meta.url)),'--next='+process.argv[2]],{stdio:'inherit'});
