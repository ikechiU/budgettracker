// Runs the bundled Google Apps Script against an in-memory sheet:  node app/src/test/js/apps_script.test.js
const fs = require("fs"), path = require("path"), vm = require("vm"), assert = require("assert");
const src = fs.readFileSync(path.join(__dirname, "../../main/res/raw/apps_script.js"), "utf8")
  .replace("__ACCESS_KEY__", "secret");

const cells = [["userId", "id", "title", "amount", "date", "category"],   // a sheet from the old script
               ["u", "old", "Rent", 900, new Date("2026-05-28T00:00:00Z"), "h"]];
const width = () => Math.max(...cells.map(r => r.length));
let columns = 6;
const sheet = {
  getDataRange: () => ({ getValues: () => cells.map(r => Array.from({ length: width() }, (_, i) => r[i] ?? "")) }),
  getLastRow: () => cells.length, getMaxColumns: () => columns,
  insertColumnsAfter: (_, n) => { columns += n; }, setFrozenRows() {},
  deleteRow: n => cells.splice(n - 1, 1),
  getRange: (r, c, h, w) => ({ setValues: v => {
    assert(w <= columns);
    // Like Sheets: a leading apostrophe marks text and isn't part of the value.
    cells[r - 1] = v[0].map(x => typeof x === "string" && x[0] === "'" ? x.slice(1)
      : (assert(!(typeof x === "string" && x[0] === "="), "formula written"), x));
  } }),
};
const ctx = vm.createContext({
  SpreadsheetApp: { getActiveSpreadsheet: () => ({ getSheetByName: () => sheet, getSpreadsheetTimeZone: () => "UTC" }) },
  LockService: { getScriptLock: () => ({ waitLock() {}, releaseLock() {} }) },
  Utilities: { formatDate: d => d.toISOString().slice(0, 10) },
  ContentService: { MimeType: {}, createTextOutput: t => ({ setMimeType: () => JSON.parse(t) }) },
});
vm.runInContext(src, ctx);
const post = b => ctx.doPost({ postData: { contents: JSON.stringify({ key: "secret", userId: "u", ...b }) } });

assert.equal(ctx.doGet().expenses, undefined);
assert.equal(post({ key: "wrong", action: "list" }).message, "Wrong access key");
assert.equal(post({ action: "add" }).message, "Unknown action");
assert.equal(post({ action: "upsert" }).message, "Missing id");
assert.equal(post({ action: "list" }).expenses[0].date, "2026-05-28");

const e = { id: "1", title: "=IMPORTXML(1)", amount: 14, date: "2026-12-01", category: "f",
            notes: "+1", baseCurrencyCode: "USD", entryRate: 1, originalAmount: 10 };
assert.equal(post({ action: "upsert", ...e }).status, "ok");
assert.deepEqual({ ...post({ action: "list" }).expenses[1] }, { userId: "u", ...e });
post({ action: "upsert", ...e, title: "Edited" });
assert.equal(cells.length, 3);
assert.equal(post({ action: "list", userId: "someone else" }).expenses.length, 0);
post({ action: "delete", id: "1", userId: "someone else" });
assert.equal(cells.length, 3);
post({ action: "delete", id: "1" });
assert.equal(cells.length, 2);
console.log("apps_script: all checks passed");
