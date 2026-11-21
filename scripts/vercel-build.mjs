// Build da Vercel: publica os estáticos do Spring (CSS/JS) na CDN.
// A fonte da verdade continua sendo src/main/resources/static; nada é duplicado no Git.
import { cpSync, existsSync, mkdirSync, readdirSync, rmSync } from "node:fs";

const SRC = "src/main/resources/static";
const OUT = "public";

if (!existsSync(SRC)) {
  console.error(`[vercel-build] pasta não encontrada: ${SRC}`);
  process.exit(1);
}

rmSync(OUT, { recursive: true, force: true });
mkdirSync(OUT, { recursive: true });
cpSync(SRC, OUT, { recursive: true });

console.log(`[vercel-build] ${SRC} -> ${OUT}/ : ${readdirSync(OUT).join(", ")}`);
