import { readFileSync, writeFileSync } from "node:fs";

// Remove this patch and the minimatch override when TypeDoc supports minimatch 11.
const sourceFile = new URL("./node-utils.js", import.meta.resolve("typedoc"));
const original = `return mini.set.some((row) => mini.matchOne(
        childPath,
        row,
        /* partial */
        true
      ));`;
const replacement = 'return mini.match(childPath.join("/"), true);';
const source = readFileSync(sourceFile, "utf8");

if (source.split(original).length === 2) {
    writeFileSync(sourceFile, source.replace(original, replacement));
} else if (!source.includes(replacement)) {
    throw new Error("TypeDoc glob code changed. Review the minimatch 11 compatibility patch.");
}
