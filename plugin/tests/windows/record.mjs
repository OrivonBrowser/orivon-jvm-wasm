// SPDX-License-Identifier: MIT
// node record.mjs <native fake_java>: writes fixtures/recorded.bin, what wasm_display.c sends for the recorded picture,
// and fixtures/recorded.picture, the final picture as the C program holds it. Needs `python3` for the descriptor 3.
import { spawnSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const here = fileURLToPath(new URL('.', import.meta.url));
const made = spawnSync('python3', ['-I', `${here}record.py`, process.argv[2], `${here}fixtures/recorded.bin`], { encoding: 'utf8', timeout: 30000 });
if (made.status !== 0) throw new Error(`record failed: ${made.stderr}`);
const picture = /^picture ([0-9a-f]+)$/m.exec(made.stdout)[1];
writeFileSync(`${here}fixtures/recorded.picture`, `${picture}\n`);
console.log(`recorded ${readFileSync(`${here}fixtures/recorded.bin`).length} bytes`);
