/**
 * Worck sheet sync, made for your own Google Sheet.
 * Paste this in your sheet: Extensions > Apps Script. Then deploy it as a web app.
 * Worck sends its changes here and gets the whole log back. The latest edit wins.
 *
 * The next line limits this script to this one sheet. It cannot open your other files.
 * @OnlyCurrentDoc
 */

// Only requests that carry this key are answered. Keep it private, like a password.
const KEY = '__KEY__';

const LOG = {
  name: 'Log',
  columns: ['Date', 'Start', 'Hours', 'Client', 'Task', 'Type', 'Status', 'Correction', 'Apps', 'Notes',
            'ID', 'Client ID', 'Job ID', 'Reminder', 'Updated'],
  fields: ['date', 'start', 'hours', 'client', 'task', 'type', 'status', 'correction', 'apps', 'notes',
           'id', 'clientID', 'originalID', 'reminder', 'updated'],
  visible: 10,
  sort: [{ column: 1, ascending: false }, { column: 2, ascending: false }]
};
const CLIENTS = {
  name: 'Clients',
  columns: ['Client', 'Main client', 'Deadline', 'ID', 'Main ID', 'Pattern', 'Updated'],
  fields: ['name', 'main', 'deadline', 'id', 'parentID', 'pattern', 'updated'],
  visible: 3,
  sort: [{ column: 1, ascending: true }]
};
const DELETED = {
  name: 'Deleted',
  columns: ['ID', 'Kind', 'Updated'],
  fields: ['id', 'kind', 'updated'],
  visible: 3
};

const TYPES = ['Talking Head', 'Reel', 'Montage', 'Motion Graphics', 'Design', 'Script Writing', 'Discussion', 'Shooting'];
const STATUSES = ['Planned', 'In progress', 'Done', 'Needs review'];

/** Runs by itself the first time Worck connects. */
function setupOnce() {
  const saved = PropertiesService.getScriptProperties();
  if (saved.getProperty('ready')) return;
  try {
    setup();
    saved.setProperty('ready', 'yes');
  } catch (error) {
    // Syncing works without this. Only edits typed in the sheet need it, so try again next time.
    console.error(error);
  }
}

/** Builds the tabs and the dropdowns. */
function setup() {
  [LOG, CLIENTS, DELETED].forEach(openTable);
  const log = openTable(LOG);
  const rows = log.getMaxRows() - 1;
  const list = values => SpreadsheetApp.newDataValidation().requireValueInList(values, true).setAllowInvalid(true).build();
  log.getRange(2, 6, rows, 1).setDataValidation(list(TYPES));
  log.getRange(2, 7, rows, 1).setDataValidation(list(STATUSES));
}

function doGet() {
  return ContentService.createTextOutput('Worck sync is running.');
}

function doPost(event) {
  try {
    const request = JSON.parse(event.postData.contents);
    if (KEY.length < 16 || request.key !== KEY) return reply({ ok: false, error: 'wrong key' });

    const lock = LockService.getScriptLock();
    lock.waitLock(20000);
    try {
      setupOnce();
      return reply(sync(request));
    } finally {
      SpreadsheetApp.flush();
      lock.releaseLock();
    }
  } catch (error) {
    return reply({ ok: false, error: String(error && error.message || error) });
  }
}

function reply(body) {
  return ContentService.createTextOutput(JSON.stringify(body)).setMimeType(ContentService.MimeType.JSON);
}

function sync(request) {
  const deleted = {};
  read(DELETED).forEach(row => { deleted[row.id] = row; });

  remove(request.deleted || [], deleted);
  merge(CLIENTS, request.clients || [], deleted);
  merge(LOG, request.jobs || [], deleted);

  return {
    ok: true,
    clients: read(CLIENTS).filter(row => row.id && row.name),
    jobs: read(LOG).filter(row => row.id && row.date && row.start),
    deleted: read(DELETED)
  };
}

/** Writes rows that are newer than what the sheet has. */
function merge(table, incoming, deleted) {
  if (!incoming.length) return;
  const sheet = openTable(table);
  const current = {};
  read(table).forEach(row => { current[row.id] = row; });
  const added = [];

  incoming.forEach(row => {
    const gone = deleted[row.id];
    if (gone) {
      if (gone.updated >= row.updated) return;
      dropRows(DELETED, [row.id]);
      delete deleted[row.id];
    }
    const old = current[row.id];
    if (old && old.updated > row.updated) return;
    const values = table.fields.map(field => toCell(row[field]));
    if (old) sheet.getRange(old.row, 1, 1, values.length).setValues([values]);
    else added.push(values);
  });

  if (added.length) {
    const first = sheet.getLastRow() + 1;
    if (first + added.length - 1 > sheet.getMaxRows()) sheet.insertRowsAfter(sheet.getMaxRows(), added.length + 100);
    const range = sheet.getRange(first, 1, added.length, table.fields.length);
    range.setNumberFormat('@');
    range.setValues(added);
  }
  if (sheet.getLastRow() > 2) {
    sheet.getRange(2, 1, sheet.getLastRow() - 1, sheet.getLastColumn()).sort(table.sort);
  }
}

function remove(incoming, deleted) {
  incoming.forEach(item => {
    const table = item.kind === 'client' ? CLIENTS : LOG;
    const row = read(table).find(candidate => candidate.id === item.id);
    if (row && row.updated > item.updated) return;
    if (row) dropRows(table, [item.id]);
    if (deleted[item.id]) return;
    deleted[item.id] = item;
    const sheet = openTable(DELETED);
    sheet.getRange(sheet.getLastRow() + 1, 1, 1, 3).setNumberFormat('@')
      .setValues([[item.id, item.kind, String(item.updated)]]);
  });
}

function dropRows(table, ids) {
  const sheet = openTable(table);
  read(table).filter(row => ids.indexOf(row.id) >= 0).reverse().forEach(row => sheet.deleteRow(row.row));
}

// ---------------------------------------------------------------- Reading

function read(table) {
  const sheet = openTable(table);
  if (sheet.getLastRow() < 2) return [];
  return sheet.getRange(2, 1, sheet.getLastRow() - 1, table.fields.length).getDisplayValues().map((cells, index) => {
    const row = { row: index + 2 };
    table.fields.forEach((field, column) => { row[field] = cells[column].trim(); });
    row.updated = Number(row.updated) || 0;
    if ('date' in row) row.date = toDate(row.date);
    if ('deadline' in row) row.deadline = toDate(row.deadline);
    if ('start' in row) row.start = toTime(row.start);
    if ('hours' in row) row.hours = Number(row.hours.replace(',', '.')) || 1;
    if ('reminder' in row) row.reminder = row.reminder === '' ? -1 : Number(row.reminder);
    if ('pattern' in row) row.pattern = Number(row.pattern) || 0;
    return row;
  });
}

/** Text that looks like a formula is stored as plain text. */
function toCell(value) {
  const text = value === null || value === undefined ? '' : String(value);
  return /^[=+\-@']/.test(text) && isNaN(Number(text)) ? "'" + text : text;
}

/** Accepts 2026-12-15, 15/12/2026 and 15-12-26. Returns '' if it is not a date. */
function toDate(text) {
  let parts = text.match(/^(\d{4})[-\/.](\d{1,2})[-\/.](\d{1,2})$/);
  if (parts) parts = [parts[1], parts[2], parts[3]];
  else {
    parts = text.match(/^(\d{1,2})[-\/.](\d{1,2})[-\/.](\d{2}|\d{4})$/);
    if (!parts) return '';
    parts = [parts[3].length === 2 ? '20' + parts[3] : parts[3], parts[2], parts[1]];
  }
  if (Number(parts[1]) < 1 || Number(parts[1]) > 12 || Number(parts[2]) < 1 || Number(parts[2]) > 31) return '';
  return parts[0] + '-' + pad(parts[1]) + '-' + pad(parts[2]);
}

/** Accepts 14:30, 2:30 pm and 2pm. Returns '' if it is not a time. */
function toTime(text) {
  const parts = text.toLowerCase().match(/^(\d{1,2})(?:[:.](\d{2}))?(?::\d{2})?\s*(am|pm)?$/);
  if (!parts) return '';
  let hour = Number(parts[1]);
  if (parts[3] === 'pm' && hour < 12) hour += 12;
  if (parts[3] === 'am' && hour === 12) hour = 0;
  if (hour > 23 || Number(parts[2] || 0) > 59) return '';
  return pad(hour) + ':' + (parts[2] || '00');
}

function pad(number) {
  return ('0' + Number(number)).slice(-2);
}

// ---------------------------------------------------------------- Editing by hand

/** Runs by itself when someone types in the sheet, so Worck picks the change up. */
function onEdit(event) {
  const sheet = event.range.getSheet();
  const table = [LOG, CLIENTS].find(candidate => candidate.name === sheet.getName());
  if (!table || event.range.getColumn() > table.visible) return;

  const first = Math.max(event.range.getRow(), 2);
  const last = event.range.getRow() + event.range.getNumRows() - 1;
  const clients = table === LOG ? read(CLIENTS) : [];

  for (let number = first; number <= last; number++) {
    const range = sheet.getRange(number, 1, 1, table.fields.length);
    const cells = range.getDisplayValues()[0];
    const get = field => cells[table.fields.indexOf(field)].trim();
    const set = (field, value) => { cells[table.fields.indexOf(field)] = toCell(value); };
    if (!get(table === LOG ? 'task' : 'name')) continue;

    if (!get('id')) set('id', Utilities.getUuid().toUpperCase());
    if (table === LOG) {
      // A row typed by hand only needs a task. The rest is filled in.
      if (!get('date')) set('date', Utilities.formatDate(new Date(), Session.getScriptTimeZone(), 'yyyy-MM-dd'));
      if (!get('start')) set('start', '10:00');
      // Tidy what was typed, so the sheet sorts correctly.
      if (toDate(get('date'))) set('date', toDate(get('date')));
      if (toTime(get('start'))) set('start', toTime(get('start')));
      if (!get('hours')) set('hours', '1');
      if (!get('type')) set('type', TYPES[0]);
      if (!get('status')) set('status', 'Done');
      if (!get('reminder')) set('reminder', '-1');
      const client = clients.find(row => label(row).toLowerCase() === get('client').toLowerCase()
        || row.name.toLowerCase() === get('client').toLowerCase());
      set('clientID', client ? client.id : '');
    } else {
      const main = read(CLIENTS).find(row => row.id !== get('id') && !row.parentID
        && row.name.toLowerCase() === get('main').toLowerCase());
      set('parentID', main ? main.id : '');
      if (!get('pattern')) set('pattern', '0');
    }
    set('updated', String(Date.now()));
    range.setNumberFormat('@').setValues([cells]);
  }
}

function label(client) {
  return client.main ? client.main + ' · ' + client.name : client.name;
}

// ---------------------------------------------------------------- Tabs

let openedBook = null;

function openBook() {
  openedBook = openedBook || SpreadsheetApp.getActiveSpreadsheet();
  return openedBook;
}

function openTable(table) {
  const book = openBook();
  const found = book.getSheetByName(table.name);
  if (found) return found;

  const sheet = book.insertSheet(table.name);
  const count = table.columns.length;
  sheet.getRange(1, 1, sheet.getMaxRows(), count).setNumberFormat('@');
  sheet.getRange(1, 1, 1, count).setValues([table.columns])
    .setFontWeight('bold').setFontColor('#ffffff').setBackground('#b3081a');
  sheet.setFrozenRows(1);
  if (table.visible < count) sheet.hideColumns(table.visible + 1, count - table.visible);
  if (table === DELETED) sheet.hideSheet();
  return sheet;
}
