import * as fs from "node:fs/promises";
import path from "node:path";
const lock=JSON.parse(await fs.readFile("package-lock.json","utf8")),notices=["DIMPage third-party runtime dependency notices\nLicenses below apply to their respective components. Tree shaking may omit portions of these dependencies.\n"];
let count=0;
for(const [relative,entry] of Object.entries(lock.packages).sort(([a],[b])=>a.localeCompare(b))){
 if(!relative||entry.dev||!relative.startsWith("node_modules/"))continue;
 const directory=path.resolve(relative);if(!directory.startsWith(path.resolve("node_modules")+path.sep))throw Error("Invalid dependency path");
 let meta;try{meta=JSON.parse(await fs.readFile(path.join(directory,"package.json"),"utf8"));}catch(error){if(entry.optional)continue;throw error;}
 const names=(await fs.readdir(directory)).filter(name=>/^(licen[cs]e|copying|notice)([-_.].*)?$|^third[_-]party[_-]licenses?(\..*)?$/i.test(name)).sort();
 if(!names.length)throw Error("License text requires review: "+meta.name);
 notices.push(`\n===== ${meta.name}@${meta.version} · ${typeof meta.license==="string"?meta.license:JSON.stringify(meta.license)} =====\n`);
 for(const name of names){const file=path.join(directory,name),stat=await fs.stat(file);if(!stat.isFile()||stat.size>524288)throw Error("License text requires review: "+meta.name);notices.push(await fs.readFile(file,"utf8"));}
 count++;
}
await fs.writeFile("src/main/resources/static/third-party-notices.txt",notices.join("\n"));
console.log("Frontend runtime license notices: "+count+" packages");
