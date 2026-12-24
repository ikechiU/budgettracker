/**
 * Budget Tracker: Google Apps Script backend, version 3
 *
 * Anyone who has both the web-app URL and the access key below can read and
 * change this sheet. Don't share them.
 */

var ACCESS_KEY = "__ACCESS_KEY__";
var SHEET_NAME = "Sheet1"; // change if your tab is named differently

var COLUMNS = ["userId", "id", "title", "amount", "date", "category",
               "notes", "baseCurrencyCode", "entryRate", "originalAmount"];
var NUMBERS = { amount: true, entryRate: true, originalAmount: true };

function doGet() {
  return reply({ status: "error", message: "Use the Budget Tracker app" });
}

function doPost(e) {
  var lock = LockService.getScriptLock();
  try {
    var p = JSON.parse(e.postData.contents);
    if (p.key !== ACCESS_KEY) return reply({ status: "error", message: "Wrong access key" });
    lock.waitLock(20000);
    if (p.action === "list")   return reply({ status: "ok", expenses: list(p.userId) });
    if (p.action === "upsert") return upsert(p);
    if (p.action === "delete") return remove(p);
    return reply({ status: "error", message: "Unknown action" });
  } catch (err) {
    return reply({ status: "error", message: err.message });
  } finally {
    lock.releaseLock();
  }
}

function list(userId) {
  var rows = getSheet().getDataRange().getValues();
  var zone = SpreadsheetApp.getActiveSpreadsheet().getSpreadsheetTimeZone();
  var out = [];
  for (var i = 1; i < rows.length; i++) {
    if (!rows[i][1] || String(rows[i][0]) !== String(userId)) continue;
    var item = {};
    for (var c = 0; c < COLUMNS.length; c++) {
      var name = COLUMNS[c], v = rows[i][c];
      if (NUMBERS[name]) item[name] = Number(v) || 0;
      else if (Object.prototype.toString.call(v) === "[object Date]")
        item[name] = Utilities.formatDate(v, zone, "yyyy-MM-dd");
      else item[name] = v === undefined || v === null ? "" : String(v);
    }
    out.push(item);
  }
  return out;
}

function upsert(p) {
  if (!p.id) return reply({ status: "error", message: "Missing id" });
  var sheet = getSheet();
  var row = COLUMNS.map(function (name) {
    var v = p[name];
    if (NUMBERS[name]) return Number(v) || 0;
    // The apostrophe makes Sheets store plain text, so "=..." can't run as a formula
    // and dates aren't reinterpreted.
    return v === undefined || v === null || v === "" ? "" : "'" + v;
  });
  var at = findRow(sheet, p);
  if (at === -1) at = sheet.getLastRow() + 1;
  sheet.getRange(at, 1, 1, COLUMNS.length).setValues([row]);
  return reply({ status: "ok" });
}

function remove(p) {
  var sheet = getSheet();
  var at = findRow(sheet, p);
  if (at !== -1) sheet.deleteRow(at);
  return reply({ status: "ok" });
}

function findRow(sheet, p) {
  var rows = sheet.getDataRange().getValues();
  for (var i = 1; i < rows.length; i++)
    if (String(rows[i][1]) === String(p.id) && String(rows[i][0]) === String(p.userId)) return i + 1;
  return -1;
}

function getSheet() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var sheet = ss.getSheetByName(SHEET_NAME) || ss.insertSheet(SHEET_NAME);
  if (sheet.getMaxColumns() < COLUMNS.length)
    sheet.insertColumnsAfter(sheet.getMaxColumns(), COLUMNS.length - sheet.getMaxColumns());
  sheet.getRange(1, 1, 1, COLUMNS.length).setValues([COLUMNS]);
  sheet.setFrozenRows(1);
  return sheet;
}

function reply(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
