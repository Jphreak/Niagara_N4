/*
================================================================================
Program: HistoryExport - Niagara N4.15
Author:  F. Lacroix
Version: v1.00
Date:    2026-12-14

Changes
-------
  v1.00  First release. Histories rolled up to a fixed interval (default
         1 hour over 365 days) into wide CSVs: timestamp + a column per
         point, one file per unit (splitByUnit) in <building>/<line name>/.
         building = and {unit} lines, COV histories time-weighted, Dry Run,
         List Histories, Cancel; runs in the background; warnings to the log.

Purpose
-------
Trend data for analysis outside Niagara (an AI tool, Excel, Python): one
file per unit with a row per interval and a column per point, instead of
exporting each history on its own. Works on a Supervisor (imported
histories) or a JACE.

What to export - histories (one line per CSV file, # = comment)
----------------------------------------------------------------
  <file name> : <history>, <history>, ...
    VAV_101 : /BXXXXX/VAV_101_ZoneTemp, /BXXXXX/VAV_101_Flow, /BXXXXX/VAV_101_Dmpr
  A history is its id, /<station>/<history name> (List Histories shows them).
  No leading / = that history name on any station:
    VAV_101 : VAV_101_ZoneTemp, VAV_101_Flow
  * = wildcard (any characters), any case. Every match gets its own column
  (with splitByUnit, one CSV per unit - see below):
    VAV_102 : /BXXXXX/VAV_102_*
  label= sets the column name (default: the history name):
    VAV_103 : temp=/BXXXXX/VAV_103_ZoneTemp, flow=/BXXXXX/VAV_103_Flow

One file per unit - {unit}
  {unit} : /BXXXXX/{unit}_ZoneTemp, /BXXXXX/{unit}_Flow, /BXXXXX/{unit}_Dmpr, /BXXXXX/OA_Temp
  Every history that matches the FIRST {unit} item names a unit
  (VAV_101_ZoneTemp -> VAV_101); each unit gets its own file with the
  other items filled in. Columns are the part of each item after {unit}
  (ZoneTemp, Flow, Dmpr), the same in every file. Items without {unit}
  (OA_Temp) go in every file. Narrow the units with a prefix:
    VAV_{unit} : /BXXXXX/VAV_{unit}_ZoneTemp, ...   (only VAV_ histories;
    files VAV_101 ..., columns ZoneTemp ...)
  The file name may add to it: AHU1_{unit} : ...
  In a {unit} item, * may only be used in the station part (any
  station: put just * between the first two slashes). Or leave the
  station off: {unit} : {unit}_ZoneTemp matches every station.

One file per unit - splitByUnit (true by default)
  A line with a wildcard in a history name writes one CSV per unit it
  matches instead of one CSV with every match:
    AHU : *AHU*returnTemp, *AHU*mixedTemp
    -> BXXXXX_AHU_01.csv, BXXXXX_AHU_02.csv ..., columns returnTemp, mixedTemp
  The unit is the history name up to the separator (_ - . space) before
  the text after the last * (the point): BXXXXX_AHU_01_returnTemp with
  *AHU*returnTemp -> unit BXXXXX_AHU_01, column returnTemp; *Flow on
  BXXXXX_VAV_101_airFlow -> unit BXXXXX_VAV_101, column airFlow.
  A pattern ending in * splits after the text before it, plus any number
  tokens right after it:
    AHU_01 : *AHU_01*   -> BXXXXX_AHU_01.csv, a column per point
    VAV : *VAV*         -> BXXXXX_VAV_101.csv ..., a column per point
  The unit files go in a sub-folder named by the text before the ':'
  (VAV : ... under building = BXXXXX -> HistoryExport/BXXXXX/VAV/).
  Split lines with the same name under the same building write into the
  same file per unit, so these give one file per VAV with all three points:
    VAV : *VAV*zoneTemp
    VAV : *VAV*airFlow
    VAV : *VAV*damperPos
  Items without a * in the name (an outside air temp) go in every unit's
  file. splitByUnit false = one CSV per line, a column per match.

Building once, then the points - building = <station>
  building = BXXXXX
  AHU : AHU*ReturnTemp, AHU*SupplyTemp
  VAV_{unit} : VAV_{unit}_ZoneTemp, VAV_{unit}_Flow
  The station applies to every line below it, until the next building
  line ("building =" alone clears it). Without a * the value matches any
  station whose name contains it (BXXXXX -> IO_BXXXXX_01, IO_BXXXXX_02);
  with * it is the station pattern as written. An item that starts with /
  keeps its own station. "station =" works the same.
  Files from lines under a building line go in a sub-folder of
  outputFolder named after it (building = BXXXXX -> HistoryExport/BXXXXX/).

listFile (optional): a text / CSV file in the station's Files with more
lines in the same format, added to the histories slot. For long lists.

Time range and rollup
---------------------
  daysBack         days to export, default 365 (0 = 365)
  startDate        AbsTime; null = daysBack before endDate
  endDate          AbsTime; null = now (later than now = now)
                   Both are rounded down to an interval boundary
                   (13:40 at 60 min = 13:00). endDate is not included:
                   the last row is the interval that ends there.
  intervalMinutes  row interval, default 60 (0 = 60). Must divide a day
                   evenly: 1, 5, 10, 15, 30, 60, 120 ... 1440
  rollup           Average (default), Last, Min or Max - what one row
                   holds for a numeric or boolean history
  skipBadStatus    true (default): records whose status is fault, down,
                   stale, disabled or null are left out

  Rows are the start of each interval (13:00 = 13:00 to 14:00), written
  as station local time, yyyy-MM-dd HH:mm (2026-03-08 13:00). At the fall
  DST change the 01:00 hour shows twice. Ending now, the last row is the
  last full interval.
  Interval-logged histories: a row with no record stays blank.
  COV histories (irregular logging): the value is held between changes,
  so every row has the value in effect, and Average is time-weighted
  (a fan on for 45 of 60 minutes = 0.75). The value before the window
  is looked up 90 days back.
  Booleans are 1 / 0 (Average = fraction of the interval on).
  Enum and string histories always give the value at the end of the
  interval (enum as its tag text).

Output (outputFolder, default file:^HistoryExport)
--------------------------------------------------
  <file name>_yyyy-MM-dd_HH-mm-ss.csv      one per line / unit
  HistoryExport_DryRun_<time>.csv          Dry Run
  HistoryExport_List_<time>.csv            List Histories
  Each kind keeps the newest maxArchives (default 10, 0 = keep all) per
  file name. Column headers carry the history's units: ZoneTemp (°C).
  The files are UTF-8 with a byte-order mark, so Excel shows the units.

Actions
-------
  Export          write the CSVs; warnings (NOT FOUND, NO DATA, history
                  starts after the window) go to the log, the first 10
                  to statusWindow
  Dry Run         check every line and history, write the Dry Run CSV;
                  no data is read
  List Histories  every history id in the station, with type, logging,
                  record count and first / last record
  Cancel          stop the run after the current history

  Every action runs in the background; running is true until it ends.
  status line 1 starts with EXPORT DONE / DRY RUN / LIST DONE / CANCELLED /
  FAILED. statusWindow keeps the last 40 lines. The log (logFilePath,
  default logs/HistoryExport.log) is new each run, older ones kept to
  maxArchives.

Imports
-------
  Module history-rt, package javax.baja.history   (add on the Imports tab)
  Everything else is written out in full.

Slots - see HistoryExport_N4_v1.00_SlotSheet.txt
================================================================================
*/

private static final String VERSION = "v1.00";
private static final String LOG_TAG = "HistoryExport";
private static final java.util.logging.Logger log =
  java.util.logging.Logger.getLogger("HistoryExport");

// Property-sheet order (Common orderSlots): grouped the way a user reads it.
private static final String[] SLOT_ORDER = {
  // about
  "version", "quickGuide",
  // last run
  "status", "running", "statusWindow",
  // what to export
  "histories", "listFile", "splitByUnit",
  // time range and rollup
  "daysBack", "startDate", "endDate", "intervalMinutes", "rollup", "skipBadStatus",
  // files and logs
  "outputFolder", "maxArchives", "logFilePath"
};

private static final String[] ROLLUPS = { "Average", "Last", "Min", "Max" };
private static final String DEFAULT_FOLDER = "file:^HistoryExport";
private static final int    COV_LOOKBACK_DAYS = 90;
private static final int    MAX_ROWS = 200000;            // rows per file
private static final long   MAX_CELLS = 5000000L;         // rows x columns per file
private static final int    MAX_LIST_BYTES = 1024 * 1024; // listFile
private static final Object[] NO_ARGS = new Object[0];

private static final String QUICK_GUIDE =
  "HistoryExport " + VERSION + " - histories to one wide CSV per unit\n" +
  "==========================================================\n" +
  "\n" +
  "histories: one line per CSV file (# = comment)\n" +
  "  VAV_101 : /BXXXXX/VAV_101_ZoneTemp, /BXXXXX/VAV_101_Flow\n" +
  "  history = /station/name (List Histories shows them)\n" +
  "  no leading /  = that name on any station\n" +
  "  *             = wildcard, each match its own column\n" +
  "  temp=/...     = column name (default: history name)\n" +
  "\n" +
  "One file per unit:\n" +
  "  {unit} : /BXXXXX/{unit}_ZoneTemp, /BXXXXX/{unit}_Flow,\n" +
  "           /BXXXXX/OA_Temp\n" +
  "  units come from the first {unit} item; columns ZoneTemp,\n" +
  "  Flow, OA_Temp in every file. * only in the station part.\n" +
  "Building once for the lines below:\n" +
  "  building = BXXXXX\n" +
  "  AHU : AHU*ReturnTemp, AHU*SupplyTemp\n" +
  "  (any station containing BXXXXX; items with / keep theirs)\n" +
  "  files go in outputFolder/BXXXXX/\n" +
  "splitByUnit (true): a wildcard line = one CSV per unit,\n" +
  "  AHU : *AHU*returnTemp -> BXXXXX_AHU_01.csv, ...\n" +
  "listFile: more lines from a file (same format).\n" +
  "\n" +
  "Range: daysBack (365) ending now, or startDate / endDate\n" +
  "  (null = not set). intervalMinutes 60 (must divide a day).\n" +
  "rollup: Average / Last / Min / Max per row. COV histories\n" +
  "  hold their value between changes (time-weighted average).\n" +
  "skipBadStatus: leave out fault / down / stale / null records.\n" +
  "\n" +
  "Actions (run in the background):\n" +
  "  Export          one CSV per line / unit, warnings to the log\n" +
  "  Dry Run         check every history, read no data\n" +
  "  List Histories  every history id in the station\n" +
  "  Cancel          stop after the current history\n" +
  "Files: outputFolder (default file:^HistoryExport), newest\n" +
  "  maxArchives kept per name. Log: logs/HistoryExport.log\n" +
  "Rows: yyyy-MM-dd HH:mm (station time).\n" +
  "\n" +
  "Dry Run CSV coversWindowStart = NO: the history starts after\n" +
  "the window start - its capacity is too small.\n";

// One CSV file: its name, columns, and items that matched nothing.
private static final class Group
{
  String name;
  String folder = "";                // sub-folder (building), "" = outputFolder
  java.util.ArrayList cols = new java.util.ArrayList();     // Col
  java.util.ArrayList missing = new java.util.ArrayList();  // item text
}

// One column: a history, what it is, and what was read from it.
private static final class Col
{
  String label;
  String id;
  String kind = "";                  // N numeric, B boolean, E enum, S string
  String logging = "";
  String units = "";
  String note = "";
  boolean cov;
  long firstEver = -1;               // first record in the history
  int records;                       // in the window
  int bad;                           // in the window, bad status
  long first = -1;
  long last = -1;
  int filled;                        // rows with a value
  double[] sum, wt, min, max, lastV; // while reading
  double[] out;                      // N / B result, NaN = blank
  String[] text;                     // E / S result, null = blank
}

// Thrown when Cancel (or a stop) clears running.
private static final class Cancelled extends Exception
{
}

// ----------------------------------------------------
// Start / stop
// ----------------------------------------------------

public void onStart() throws Exception
{
  setVersion(VERSION);
  setQuickGuide(QUICK_GUIDE);
  orderSlots(SLOT_ORDER);
  BDynamicEnum e = enumWithChoices(getRollup(), ROLLUPS, 0);
  if (e != null) setRollup(e);
  if (getRunning())
  {
    setRunning(false);
    addStatusLine("Station restarted during a run - it did not finish; run it again");
  }
}

public void onExecute() throws Exception
{
}

public void onStop() throws Exception
{
  setRunning(false);                 // a running job stops at its next check
}

// ----------------------------------------------------
// Actions
// ----------------------------------------------------

public void onExport() throws Exception
{
  startJob("EXPORT");
}

public void onDryRun() throws Exception
{
  startJob("DRY RUN");
}

public void onListHistories() throws Exception
{
  startJob("LIST");
}

public void onCancel() throws Exception
{
  if (!getRunning())
  {
    addStatusLine("Cancel ignored - nothing running");
    return;
  }
  setRunning(false);
  addStatusLine("Cancel requested - stops after the current history");
}

// One run at a time, in its own thread so the action returns at once.
private void startJob(final String mode)
{
  if (getRunning())
  {
    String m = "Busy - a run is already going (Cancel stops it)";
    addStatusLine(m);
    reportWarn(fitStatus(m));
    return;
  }
  archiveAndPrune(resolveLogPath(), "LOG");
  setRunning(true);
  addStatusLine(mode + " started");
  Runnable job = new Runnable()
  {
    public void run()
    {
      runJob(mode);
    }
  };
  try
  {
    Thread t = new Thread(job, "HistoryExport:" + getComponent().getName());
    t.setDaemon(true);
    t.start();
  }
  catch (Throwable t)
  {
    job.run();                       // thread refused - run here
  }
}

private void runJob(String mode)
{
  long t0 = System.currentTimeMillis();
  String result;
  try
  {
    if (mode.equals("LIST")) result = listHistories();
    else result = exportAll(mode.equals("DRY RUN"));
  }
  catch (Cancelled c)
  {
    result = "CANCELLED - " + mode + " stopped, nothing more written";
  }
  catch (Throwable t)
  {
    result = "FAILED - " + mode + ": " + describeException(t);
  }
  setRunning(false);
  result = result + " (" + ((System.currentTimeMillis() - t0 + 500) / 1000) + " s)";
  addStatusLine(result);
  if (result.startsWith("FAILED") || result.startsWith("CANCELLED") ||
      result.indexOf("warning") >= 0)
    reportWarn(fitStatus(result));
  else
    reportInfo(fitStatus(result));
}

// Progress on the status line (not logged - the log gets one line per file).
private void progress(String m)
{
  setStatus("[" + now() + "] " + fitStatus(m));
}

private void checkCancel() throws Cancelled
{
  if (!getRunning()) throw new Cancelled();
}

// ----------------------------------------------------
// Export / Dry Run
// ----------------------------------------------------

private String exportAll(boolean dry) throws Exception
{
  String mode = dry ? "DRY RUN" : "EXPORT";
  int ivMin = intSlot("intervalMinutes", 60);
  if (ivMin <= 0) ivMin = 60;
  if (ivMin > 1440 || 1440 % ivMin != 0)
    return "FAILED - intervalMinutes must divide a day evenly (1, 5, 10, 15, 30, 60, "
         + "120 ... 1440); it is " + ivMin;
  long iv = ivMin * 60000L;
  long[] w = window(iv);
  long start = w[0];
  long end = w[1];
  int n = (int) ((end - start + iv - 1) / iv);
  if (n > MAX_ROWS)
    return "FAILED - " + n + " rows per file is over the " + MAX_ROWS
         + " limit: use a larger intervalMinutes or fewer days";
  String rollup = trimOr(enumTag(getRollup()), "Average");
  boolean skipBad = getSkipBadStatus();
  String range = stamp(start) + " to " + stamp(end) + ", " + ivMin + " min, " + rollup;
  logInfo(mode + " " + range);

  String spec = specText();
  Object conn = openConnection();
  try
  {
    String[] ids = historyIds(conn, neededStations(spec), mode);
    java.util.ArrayList notes = new java.util.ArrayList();
    java.util.ArrayList groups = buildGroups(spec, ids, notes);
    for (int i = 0; i < notes.size(); i++) addStatusLine((String) notes.get(i));
    if (groups.isEmpty())
      return "FAILED - nothing to export: "
           + (notes.isEmpty() ? "histories is blank" : (String) notes.get(0));

    String folder = ordSlot("outputFolder", DEFAULT_FOLDER);
    if (resolveToFile(folder) == null) return "FAILED - outputFolder: " + lastPathError;

    StringBuffer csv = new StringBuffer();
    if (dry)
      csv.append("file,column,historyId,type,logging,units,records,firstRecord,lastRecord,"
               + "coversWindowStart,note,windowStart,windowEnd,intervalMinutes,rollup\n");
    else
      csv.append("file,column,historyId,type,logging,units,recordsInWindow,badStatusSkipped,"
               + "firstInWindow,lastInWindow,rowsWithData,rows,coveragePct,note,"
               + "windowStart,windowEnd,intervalMinutes,rollup\n");
    String tail = "," + csvEscape(stamp(start)) + "," + csvEscape(stamp(end)) + ","
                + ivMin + "," + csvEscape(rollup) + "\n";

    for (int i = 0; i < notes.size(); i++)
      csv.append(dry ? ",,,,,,,,,," : ",,,,,,,,,,,,,")
         .append(csvEscape("LINE: " + notes.get(i))).append(tail);

    int files = 0, cols = 0, warnings = notes.size(), done = 0;
    java.util.ArrayList warn = new java.util.ArrayList();   // Export: to the log
    for (int i = 0; i < notes.size(); i++) warn.add((String) notes.get(i));
    boolean cancelled = false;
    for (int gi = 0; gi < groups.size(); gi++)
    {
      Group g = (Group) groups.get(gi);
      try
      {
        checkCancel();
        String fileName = (g.folder.length() > 0 ? g.folder + "/" : "") + g.name + ".csv";
        for (int k = 0; k < g.missing.size(); k++)
        {
          warnings++;
          warn.add(fileName + ": NOT FOUND - no history matches " + g.missing.get(k));
          csv.append(csvEscape(fileName)).append(",,").append(csvEscape((String) g.missing.get(k)))
             .append(dry ? ",,,,,,,," : ",,,,,,,,,,,").append("NOT FOUND - no history matches")
             .append(tail);
        }
        if ((long) n * g.cols.size() > MAX_CELLS)
        {
          warnings++;
          warn.add(fileName + ": SKIPPED - " + g.cols.size() + " columns x " + n
                   + " rows is too big for one file; split the line");
          csv.append(csvEscape(fileName)).append(dry ? ",,,,,,,,,," : ",,,,,,,,,,,,,")
             .append(csvEscape("SKIPPED - " + g.cols.size() + " columns x " + n
                               + " rows is too big for one file; split the line"))
             .append(tail);
          continue;
        }
        if (g.cols.isEmpty()) continue;

        for (int ci = 0; ci < g.cols.size(); ci++)
        {
          Col c = (Col) g.cols.get(ci);
          checkCancel();
          progress(mode + " - file " + (gi + 1) + " of " + groups.size() + " (" + g.name
                   + "), column " + (ci + 1) + " of " + g.cols.size() + ": " + c.id);
          if (dry) csv.append(dryRow(conn, c, fileName, start)).append(tail);
          else
          {
            try
            {
              readCol(conn, c, start, end, iv, n, skipBad);
              finishCol(c, n, rollup);
            }
            catch (Cancelled x) { throw x; }
            catch (Throwable t)
            {
              c.note = "READ FAILED: " + describeException(t);
              c.out = null;
              c.text = null;
            }
            csv.append(summaryRow(c, fileName, start, n, iv)).append(tail);
          }
          if (isWarning(c.note))
          {
            warnings++;
            warn.add(fileName + " " + c.label + " (" + c.id + "): " + c.note);
          }
          cols++;
        }
        if (!dry)
        {
          String dir = (g.folder.length() > 0) ? folder + "/" + g.folder + "/" : folder;
          java.io.File f = resolveOutputFile(dir, g.name + ".csv", true);
          if (f == null) return "FAILED - outputFolder: " + lastPathError;
          writeTextFile(f, withBom(dataCsv(g, start, n, iv)));
          pruneRunFiles(f);
          writeToLog(fileName + ": " + g.cols.size() + " columns, " + n + " rows -> " + f.getName());
          for (int ci = 0; ci < g.cols.size(); ci++)
          {
            Col c = (Col) g.cols.get(ci);
            c.out = null;
            c.text = null;
          }
        }
        files++;
      }
      catch (Cancelled x)
      {
        cancelled = true;
        break;
      }
    }

    String w2 = warnings == 0 ? "" : ", " + warnings + " warning" + (warnings == 1 ? "" : "s");
    if (dry)
    {
      java.io.File sf = resolveOutputFile(folder, LOG_TAG + "_DryRun.csv", true);
      if (sf == null) return "FAILED - outputFolder: " + lastPathError;
      writeTextFile(sf, withBom(csv.toString()));
      pruneRunFiles(sf);
      if (cancelled)
        return "CANCELLED - DRY RUN stopped after " + files + " of " + groups.size()
             + " files" + w2 + " -> " + sf.getName();
      return "DRY RUN - " + groups.size() + " files, " + cols + " columns, " + n
           + " rows each (" + range + ")" + w2 + " -> " + sf.getName();
    }

    // Export: warnings to the log, the first ones to statusWindow
    for (int i = 0; i < warn.size(); i++)
    {
      writeToLog("WARNING " + warn.get(i));
      if (i < 10) addStatusLine("WARNING " + warn.get(i));
    }
    if (warn.size() > 10) addStatusLine("... " + (warn.size() - 10) + " more warnings in the log");
    if (warnings > 0) w2 = w2 + " (in the log)";
    if (cancelled)
      return "CANCELLED - EXPORT stopped after " + files + " of " + groups.size() + " files" + w2;
    if (files == 0)
      return "NOTHING EXPORTED - no history found for any line" + w2;
    return "EXPORT DONE - " + files + " files, " + cols + " columns, " + n + " rows each ("
         + range + ")" + w2 + " in " + folder;
  }
  finally
  {
    closeQuietly(conn);
  }
}

// [start, end) of this run in ms, both on an interval boundary.
private long[] window(long iv) throws Exception
{
  long floorNow = floorToInterval(System.currentTimeMillis(), iv);
  int days = intSlot("daysBack", 365);
  if (days <= 0) days = 365;
  long sd = absMillis(getStartDate());
  long ed = absMillis(getEndDate());
  long start, end;
  if (sd >= 0)
  {
    start = floorToInterval(sd, iv);
    end = (ed >= 0) ? floorToInterval(ed, iv) : addDays(start, days);
  }
  else
  {
    end = (ed >= 0) ? floorToInterval(ed, iv) : floorNow;
    start = addDays(end, -days);
  }
  if (end > floorNow) end = floorNow;
  if (start >= end)
    throw new IllegalArgumentException("the window is empty - startDate " + stamp(start)
                                       + " is not before endDate / now " + stamp(end)
                                       + " (both rounded down to the interval)");
  return new long[]{ start, end };
}

// An AbsTime slot's ms, -1 when null / not set.
private long absMillis(BAbsTime t)
{
  if (t == null || t.isNull() || t.getMillis() <= 0) return -1;
  return t.getMillis();
}

// Rounded down to an interval boundary in local time (13:40 -> 13:00 at 60 min).
private long floorToInterval(long ms, long iv)
{
  java.util.TimeZone tz = java.util.TimeZone.getDefault();
  long local = ms + tz.getOffset(ms);
  return local - (local % iv) - tz.getOffset(ms);
}

private long addDays(long ms, int days)
{
  java.util.Calendar c = java.util.Calendar.getInstance();
  c.setTimeInMillis(ms);
  c.add(java.util.Calendar.DAY_OF_MONTH, days);
  return c.getTimeInMillis();
}

// "yyyy-MM-dd HH:mm" local, for status and the summary.
private String stamp(long ms)
{
  if (ms < 0) return "";
  return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(ms));
}

// histories slot + listFile.
private String specText() throws Exception
{
  String t = getHistories();
  if (t == null) t = "";
  String lf = ordSlot("listFile", null);
  if (lf != null)
  {
    try { t = t + "\n" + readOrdText(lf, MAX_LIST_BYTES); }
    catch (Exception e) { throw new Exception("listFile: " + e.getMessage()); }
  }
  return t;
}

// ----------------------------------------------------
// Lines -> files and columns
// ----------------------------------------------------

private java.util.ArrayList buildGroups(String spec, String[] ids, java.util.ArrayList notes)
{
  java.util.ArrayList groups = new java.util.ArrayList();
  String[] lines = spec.split("\r\n|\n|\r");
  String building = null;            // station pattern from a building line
  String folder = "";                // its sub-folder name
  boolean split = boolOf(getComponent(), "splitByUnit", true);
  java.util.HashMap units = new java.util.HashMap();   // folder|unit -> Group (split lines)
  for (int li = 0; li < lines.length; li++)
  {
    String line = lines[li].trim();
    if (line.length() == 0 || line.startsWith("#")) continue;
    String b = buildingValue(line);
    if (b != null)
    {
      building = stationPattern(b);
      folder = (building == null) ? "" : trimSeparators(fileSafe(b.replace("*", "").replace("/", "")));
      if (folder.equals("export")) folder = "";
      if (building != null && !anyStation(building, ids))
        notes.add("line " + (li + 1) + ": no station matches building " + b);
      continue;
    }
    int first = groups.size();
    addLine(line, li + 1, building, split, folder, units, ids, groups, notes);
    for (int i = first; i < groups.size(); i++)
    {
      Group g = (Group) groups.get(i);
      if (g.folder.length() == 0) g.folder = folder;   // split groups have their own
    }
  }
  // unique, file-safe names per folder (case-insensitive)
  java.util.HashSet used = new java.util.HashSet();
  for (int i = 0; i < groups.size(); i++)
  {
    Group g = (Group) groups.get(i);
    String base = fileSafe(g.name);
    String name = base;
    String key = g.folder.toLowerCase() + "/";
    for (int k = 2; used.contains(key + name.toLowerCase()); k++) name = base + "_" + k;
    used.add(key + name.toLowerCase());
    g.name = name;
    dropDuplicateCols(g);
    uniqueLabels(g);
  }
  return groups;
}

// One "file name : items" line -> its groups (files).
private void addLine(String line, int lineNo, String building, boolean split, String folder,
                     java.util.HashMap units, String[] ids, java.util.ArrayList groups,
                     java.util.ArrayList notes)
{
  int li = lineNo - 1;
  int colon = line.indexOf(':');
  if (colon < 0)
  {
    notes.add("line " + (li + 1) + " has no ':' (file name : histories) - skipped: " + clipText(line));
    return;
  }
  String gname = line.substring(0, colon).trim();
  String[] items = line.substring(colon + 1).split(",");
  for (int i = 0; i < items.length; i++) items[i] = withBuilding(items[i], building);
  boolean unitLine = gname.indexOf("{unit}") >= 0;
  for (int i = 0; i < items.length && !unitLine; i++)
    if (items[i].indexOf("{unit}") >= 0) unitLine = true;

  if (unitLine)
  {
    expandUnits(gname, items, ids, groups, notes, li + 1);
    return;
  }
  if (gname.length() == 0)
  {
    notes.add("line " + (li + 1) + " has no file name before ':' - skipped");
    return;
  }
  String sub = trimSeparators(fileSafe(gname));    // split files: <building>/<name>/
  String splitFolder = (folder.length() > 0) ? folder + "/" + sub : sub;
  if (split && splitUnits(items, ids, splitFolder, units, groups)) return;
  Group g = new Group();
  g.name = gname;
  for (int i = 0; i < items.length; i++) addItem(g, items[i], null, ids);
  if (g.cols.isEmpty() && g.missing.isEmpty())
  {
    notes.add("line " + (li + 1) + " (" + gname + ") lists no histories - skipped");
    return;
  }
  groups.add(g);
}

// splitByUnit: a line with a wildcard in a history name -> its matches go
// in one group per unit. units (folder|unit -> Group) is shared by every
// line, so split lines under the same building fill the same file per unit.
// Items without a * in the name, and items that matched nothing, go in
// every unit's group of this line. False when the line has no wildcard
// item or nothing matched one (the caller makes one group).
private boolean splitUnits(String[] items, String[] ids, String folder,
                           java.util.HashMap units, java.util.ArrayList groups)
{
  java.util.ArrayList mine = new java.util.ArrayList();   // this line's unit groups
  java.util.ArrayList names = new java.util.ArrayList();
  Group common = new Group();                             // in every unit's file
  for (int i = 0; i < items.length; i++)
  {
    String pattern = items[i].trim();
    if (pattern.length() == 0) continue;
    String label = null;
    int eq = pattern.indexOf('=');
    if (eq > 0)
    {
      label = pattern.substring(0, eq).trim();
      pattern = pattern.substring(eq + 1).trim();
    }
    String namePat = nameOf(pattern);
    java.util.ArrayList hits = (namePat.indexOf('*') < 0) ? null : matchIds(pattern, ids);
    if (hits == null || hits.isEmpty())
    {
      addItem(common, items[i], null, ids);               // a column, or NOT FOUND
      continue;
    }
    for (int h = 0; h < hits.size(); h++)
    {
      String id = (String) hits.get(h);
      String[] up = unitAndPoint(nameOf(id), namePat);
      String key = folder.toLowerCase() + "|" + up[0].toLowerCase();
      Group g = (Group) units.get(key);
      if (g == null)
      {
        g = new Group();
        g.name = up[0];
        g.folder = folder;
        units.put(key, g);
      }
      if (!mine.contains(g))
      {
        mine.add(g);
        names.add(up[0]);
      }
      Col c = new Col();
      c.id = id;
      c.label = (label != null && label.length() > 0) ? label
              : (up[1].length() > 0 ? up[1] : nameOf(id));
      g.cols.add(c);
    }
  }
  if (mine.isEmpty()) return false;
  String[] keys = new String[names.size()];
  for (int i = 0; i < keys.length; i++) keys[i] = (String) names.get(i);
  int[] order = naturalOrder(keys);
  for (int k = 0; k < order.length; k++)
  {
    Group g = (Group) mine.get(order[k]);
    for (int i = 0; i < common.cols.size(); i++)
    {
      Col src = (Col) common.cols.get(i);
      Col c = new Col();
      c.id = src.id;
      c.label = src.label;
      g.cols.add(c);
    }
    for (int i = 0; i < common.missing.size(); i++)
      if (!g.missing.contains(common.missing.get(i))) g.missing.add(common.missing.get(i));
    if (!groups.contains(g)) groups.add(g);
  }
  return true;
}

// The same history twice in one file (two lines both list it): keep the first.
private void dropDuplicateCols(Group g)
{
  java.util.HashSet seen = new java.util.HashSet();
  java.util.ArrayList keep = new java.util.ArrayList();
  for (int i = 0; i < g.cols.size(); i++)
  {
    Col c = (Col) g.cols.get(i);
    if (seen.add(c.id.toLowerCase())) keep.add(c);
  }
  g.cols = keep;
}

// Unit and point of a history name matched by a name pattern with a *.
// The point is the text after the last *, widened back to the separator
// before it (*AHU*returnTemp on BXXXXX_AHU_01_returnTemp -> BXXXXX_AHU_01 +
// returnTemp; *Flow on BXXXXX_VAV_101_airFlow -> BXXXXX_VAV_101 + airFlow).
// A pattern ending in * splits after the text before that *, plus the
// number tokens right after it (*VAV* on BXXXXX_VAV_101_zoneTemp ->
// BXXXXX_VAV_101 + zoneTemp).
private String[] unitAndPoint(String name, String namePat)
{
  int last = namePat.lastIndexOf('*');
  String suffix = namePat.substring(last + 1);
  int cut = -1;
  if (suffix.length() > 0 && name.length() > suffix.length())
  {
    int start = name.length() - suffix.length();         // the suffix starts here
    if (isSeparator(name.charAt(start))) cut = start;
    else
      for (int i = start - 1; i > 0 && cut < 0; i--) if (isSeparator(name.charAt(i))) cut = i;
    if (cut < 0) cut = start;
  }
  else if (suffix.length() == 0)
  {
    int prev = (last > 0) ? namePat.lastIndexOf('*', last - 1) : -1;
    String lit = namePat.substring(prev + 1, last);
    int at = (lit.length() == 0) ? -1 : name.toLowerCase().lastIndexOf(lit.toLowerCase());
    if (at >= 0)
    {
      cut = at + lit.length();
      while (cut < name.length() && isSeparator(name.charAt(cut)))  // _101_ after VAV
      {
        int e = cut + 1;
        while (e < name.length() && Character.isDigit(name.charAt(e))) e++;
        if (e == cut + 1 || e >= name.length() || !isSeparator(name.charAt(e))) break;
        cut = e;
      }
    }
  }
  String unit = (cut > 0) ? trimSeparators(name.substring(0, cut)) : "";
  String point = (cut > 0) ? trimSeparators(name.substring(cut)) : "";
  if (unit.length() == 0) { unit = name; point = ""; }
  return new String[]{ unit, point };
}

private boolean isSeparator(char c)
{
  return c == '_' || c == '-' || c == '.' || c == ' ';
}

// The value of a "building = ..." or "station = ..." line, null for any
// other line.
private String buildingValue(String line)
{
  int eq = line.indexOf('=');
  if (eq < 0) return null;
  int colon = line.indexOf(':');
  if (colon >= 0 && colon < eq) return null;
  String key = line.substring(0, eq).trim().toLowerCase();
  if (!key.equals("building") && !key.equals("station")) return null;
  return line.substring(eq + 1).trim();
}

// Building value -> station pattern (/... form); null clears it.
// No * = any station whose name contains it.
private String stationPattern(String v)
{
  String s = v.trim();
  while (s.startsWith("/")) s = s.substring(1);
  while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
  if (s.length() == 0) return null;
  if (s.indexOf('*') < 0) s = "*" + s + "*";
  return "/" + s;
}

private boolean anyStation(String stPat, String[] ids)
{
  for (int i = 0; i < ids.length; i++)
    if (wildcardMatch(stationOf(ids[i]), stPat)) return true;
  return false;
}

// An item with the building's station put in front, unless it names its
// own station (has a /) or no building is set. Keeps a label=.
private String withBuilding(String item, String building)
{
  String s = item.trim();
  if (building == null || s.length() == 0) return item;
  String label = "";
  int eq = s.indexOf('=');
  if (eq > 0)
  {
    label = s.substring(0, eq).trim() + "=";
    s = s.substring(eq + 1).trim();
  }
  if (s.length() == 0 || s.indexOf('/') >= 0) return item;
  return label + building + "/" + s;
}

// One item ("label=pattern" or "pattern") -> a column per matching history.
// defaultLabel (a {unit} item) names the column when no label= is given.
private void addItem(Group g, String item, String defaultLabel, String[] ids)
{
  String pattern = item.trim();
  if (pattern.length() == 0) return;
  String label = null;
  int eq = pattern.indexOf('=');
  if (eq > 0)
  {
    label = pattern.substring(0, eq).trim();
    pattern = pattern.substring(eq + 1).trim();
  }
  java.util.ArrayList hits = matchIds(pattern, ids);
  if (hits.isEmpty())
  {
    String p = (pattern.indexOf('/') > 0) ? "/" + pattern : pattern;
    String st = p.startsWith("/") ? stationOf(p) : "";
    if (st.length() > 0 && !anyStation(st, ids))
      g.missing.add(pattern + " (no station matches " + st + ")");
    else
      g.missing.add(pattern);
    return;
  }
  for (int i = 0; i < hits.size(); i++)
  {
    String id = (String) hits.get(i);
    Col c = new Col();
    c.id = id;
    if (label != null && label.length() > 0)
      c.label = (hits.size() == 1) ? label : label + "_" + nameOf(id);
    else if (defaultLabel != null && hits.size() == 1)
      c.label = defaultLabel;
    else
      c.label = nameOf(id);
    g.cols.add(c);
  }
}

// Ids matching a pattern: /station/name (wildcards anywhere), or a bare
// name matched against the history name on any station.
private java.util.ArrayList matchIds(String pattern, String[] ids)
{
  java.util.ArrayList out = new java.util.ArrayList();
  String p = pattern.trim();
  if (p.indexOf('/') > 0) p = "/" + p;               // BXXXXX/VAV_101_Flow
  boolean full = p.startsWith("/");
  for (int i = 0; i < ids.length; i++)
    if (wildcardMatch(full ? ids[i] : nameOf(ids[i]), p)) out.add(ids[i]);
  return out;
}

// A {unit} line -> one file per unit found by its first {unit} item.
private void expandUnits(String gname, String[] items, String[] ids,
                         java.util.ArrayList groups, java.util.ArrayList notes, int lineNo)
{
  String[] labels = new String[items.length];
  String[] pats = new String[items.length];
  int finder = -1;
  for (int i = 0; i < items.length; i++)
  {
    String s = items[i].trim();
    int eq = s.indexOf('=');
    labels[i] = (eq > 0) ? s.substring(0, eq).trim() : null;
    pats[i] = (eq > 0) ? s.substring(eq + 1).trim() : s;
    if (pats[i].indexOf('/') > 0) pats[i] = "/" + pats[i];
    if (finder < 0 && pats[i].indexOf("{unit}") >= 0) finder = i;
  }
  if (finder < 0)
  {
    notes.add("line " + lineNo + ": {unit} in the file name but no history item has {unit} - skipped");
    return;
  }
  String p = pats[finder];
  int slash = p.lastIndexOf('/');
  String stPat = (slash >= 0) ? p.substring(0, slash) : null;
  String namePat = (slash >= 0) ? p.substring(slash + 1) : p;
  int u = namePat.indexOf("{unit}");
  if (u < 0 || namePat.indexOf('*') >= 0 || namePat.indexOf("{unit}", u + 1) >= 0 ||
      (stPat != null && stPat.indexOf("{unit}") >= 0))
  {
    notes.add("line " + lineNo + ": in '" + p + "' use {unit} once in the history name, and * only "
              + "in the station part - skipped");
    return;
  }
  String pre = namePat.substring(0, u).toLowerCase();
  String suf = namePat.substring(u + 6).toLowerCase();

  java.util.ArrayList units = new java.util.ArrayList();
  java.util.HashSet seen = new java.util.HashSet();
  for (int i = 0; i < ids.length; i++)
  {
    if (stPat != null && !wildcardMatch(stationOf(ids[i]), stPat)) continue;
    String name = nameOf(ids[i]);
    String low = name.toLowerCase();
    if (low.length() <= pre.length() + suf.length()) continue;
    if (!low.startsWith(pre) || !low.endsWith(suf)) continue;
    String unit = name.substring(pre.length(), name.length() - suf.length());
    if (seen.add(unit.toLowerCase())) units.add(unit);
  }
  if (units.isEmpty())
  {
    notes.add("line " + lineNo + ": no history matches " + p + " - no files");
    return;
  }
  String[] keys = new String[units.size()];
  for (int i = 0; i < keys.length; i++) keys[i] = (String) units.get(i);
  int[] order = naturalOrder(keys);

  for (int k = 0; k < order.length; k++)
  {
    String unit = keys[order[k]];
    Group g = new Group();
    if (gname.indexOf("{unit}") >= 0) g.name = gname.replace("{unit}", unit);
    else g.name = (gname.length() == 0) ? unit : gname + "_" + unit;
    for (int i = 0; i < items.length; i++)
    {
      if (pats[i].length() == 0) continue;
      boolean hasUnit = pats[i].indexOf("{unit}") >= 0;
      String item = pats[i].replace("{unit}", unit);
      if (labels[i] != null) item = labels[i] + "=" + item;
      addItem(g, item, hasUnit ? unitLabel(pats[i]) : null, ids);
    }
    groups.add(g);
  }
}

// Column name for a {unit} item: the part of its history name after {unit}
// (or before it, when nothing follows), without separators:
// /BXXXXX/{unit}_ZoneTemp -> ZoneTemp, VAV_{unit}_Flow -> Flow.
private String unitLabel(String pattern)
{
  String name = nameOf(pattern);
  int u = name.indexOf("{unit}");
  String after = (u < 0) ? name : trimSeparators(name.substring(u + 6));
  if (after.length() > 0) return after;
  String before = (u < 0) ? "" : trimSeparators(name.substring(0, u));
  return (before.length() > 0) ? before : "value";
}

private String trimSeparators(String s)
{
  int a = 0, b = s.length();
  while (a < b && "_-. ".indexOf(s.charAt(a)) >= 0) a++;
  while (b > a && "_-. ".indexOf(s.charAt(b - 1)) >= 0) b--;
  return s.substring(a, b);
}

// Same label twice in one file: add the station, then a number.
private void uniqueLabels(Group g)
{
  java.util.HashMap count = new java.util.HashMap();
  for (int i = 0; i < g.cols.size(); i++)
  {
    String k = ((Col) g.cols.get(i)).label.toLowerCase();
    count.put(k, count.containsKey(k) ? Integer.valueOf(((Integer) count.get(k)).intValue() + 1)
                                      : Integer.valueOf(1));
  }
  java.util.HashSet used = new java.util.HashSet();
  for (int i = 0; i < g.cols.size(); i++)
  {
    Col c = (Col) g.cols.get(i);
    String base = c.label;
    if (((Integer) count.get(base.toLowerCase())).intValue() > 1)
      base = base + "_" + stationOf(c.id).replace("/", "");
    String name = base;
    for (int k = 2; used.contains(name.toLowerCase()); k++) name = base + "_" + k;
    used.add(name.toLowerCase());
    c.label = name;
  }
}

private String nameOf(String id)
{
  int s = id.lastIndexOf('/');
  return (s >= 0) ? id.substring(s + 1) : id;
}

private String stationOf(String id)
{
  int s = id.lastIndexOf('/');
  return (s > 0) ? id.substring(0, s) : "";
}

// Letters, digits, space, _ . - kept; anything else becomes _.
private String fileSafe(String s)
{
  StringBuffer b = new StringBuffer();
  for (int i = 0; i < s.length(); i++)
  {
    char c = s.charAt(i);
    boolean ok = Character.isLetterOrDigit(c) || c == ' ' || c == '_' || c == '.' || c == '-';
    b.append(ok ? c : '_');
  }
  String r = b.toString().trim();
  return r.length() == 0 ? "export" : r;
}

private String clipText(String s)
{
  return (s.length() <= 60) ? s : s.substring(0, 57) + "...";
}

// ----------------------------------------------------
// History database
// ----------------------------------------------------

private Object openConnection() throws Exception
{
  javax.baja.history.BHistoryService svc = (javax.baja.history.BHistoryService)
    Sys.getService(javax.baja.history.BHistoryService.TYPE);
  Object db = svc.getDatabase();
  Object conn;
  try { conn = call(db, "getDbConnection", new Object[]{ null }); }
  catch (NoSuchMethodException e) { conn = call(db, "getConnection", new Object[]{ null }); }
  if (conn == null) throw new Exception("the history database gave no connection");
  return conn;
}

// History ids (/station/name) in natural order. stationPats: the station
// patterns the lines name (/IO_BXXXXX_01, /*BXXXXX*); null = every station.
// The history space shows its stations at the top or under a grouping
// (Default (All) next to byEquipSite / bySiteTag); the level that holds
// them is found first, so tag groupings are never walked.
private String[] historyIds(Object conn, java.util.ArrayList stationPats, String mode)
  throws Exception
{
  long t0 = System.currentTimeMillis();
  java.util.ArrayList out = new java.util.ArrayList();
  java.util.HashSet seen = new java.util.HashSet();
  int stations = 0;
  String how = "";
  progress(mode + " - finding the stations in the history space");

  javax.baja.nav.BINavNode parent = null;
  String top = "";
  Object root = null;
  try { root = javax.baja.naming.BOrd.make("history:").resolve().get(); }
  catch (Exception ignore) { }
  if (root instanceof javax.baja.nav.BINavNode)
  {
    javax.baja.nav.BINavNode r = (javax.baja.nav.BINavNode) root;
    javax.baja.nav.BINavNode[] kids = r.getNavChildren();
    if (countStations(kids) > 0) parent = r;
    // a "Default ..." grouping first: the tag groupings are slow to open
    for (int pass = 0; pass < 2 && parent == null; pass++)
      for (int i = 0; parent == null && kids != null && i < kids.length; i++)
      {
        boolean dflt = kids[i].getNavName().toLowerCase().startsWith("default");
        if ((pass == 0) != dflt) continue;
        top = top + (top.length() == 0 ? "" : ", ") + kids[i].getNavName();
        if (idOf(kids[i]) != null) continue;
        javax.baja.nav.BINavNode[] g = kids[i].getNavChildren();
        if (countStations(g) > 0) parent = kids[i];
      }
  }

  if (parent != null)
  {
    how = "history space (" + (parent == root ? "top level" : parent.getNavName()) + ")";
    javax.baja.nav.BINavNode[] devs = parent.getNavChildren();
    for (int i = 0; devs != null && i < devs.length; i++)
    {
      if (!isStationNode(devs[i])) continue;
      String st = "/" + devs[i].getNavName();
      if (!stationWanted(st, stationPats)) continue;
      checkCancel();
      stations++;
      progress(mode + " - listing histories on " + devs[i].getNavName() + " (station "
               + (i + 1) + " of " + devs.length + ")");
      collectIds(devs[i], out, seen, 1);
    }
  }
  else
  {
    if (top.length() > 0) addStatusLine("No stations found in the history space (top: " + top + ")");
    boolean wild = (stationPats == null);
    for (int i = 0; stationPats != null && i < stationPats.size(); i++)
    {
      String st = (String) stationPats.get(i);
      if (st.indexOf('*') >= 0) { wild = true; continue; }
      try                            // a station named in full: history:/<station>
      {
        Object dev = javax.baja.naming.BOrd.make("history:" + st).resolve().get();
        checkCancel();
        stations++;
        how = "history:/<station>";
        collectIds(dev, out, seen, 1);
      }
      catch (Cancelled c) { throw c; }
      catch (Exception ignore) { }
    }
    if (wild)
    {
      how = "history database";
      progress(mode + " - listing every history in the database");
      Object arr = null;
      try { arr = call(conn, "getHistories", NO_ARGS); }
      catch (Exception ignore) { }
      if (arr instanceof Object[])
      {
        Object[] a = (Object[]) arr;
        java.util.HashSet sts = new java.util.HashSet();
        for (int i = 0; i < a.length; i++)
        {
          if ((i & 1023) == 0) checkCancel();
          String id = idOf(a[i]);
          if (id != null && stationWanted(stationOf(id), stationPats) && seen.add(id))
          {
            out.add(id);
            sts.add(stationOf(id));
          }
        }
        stations = sts.size();
      }
    }
  }

  String[] ids = new String[out.size()];
  for (int i = 0; i < ids.length; i++) ids[i] = (String) out.get(i);
  int[] order = naturalOrder(ids);
  String[] sorted = new String[ids.length];
  for (int i = 0; i < ids.length; i++) sorted[i] = ids[order[i]];
  addStatusLine(sorted.length + " histories on " + stations
                + (stationPats == null ? " stations (all)" : " matching stations")
                + " listed from the " + (how.length() == 0 ? "history space" : how) + " in "
                + ((System.currentTimeMillis() - t0 + 500) / 1000) + " s");
  return sorted;
}

// A station node in the history space: not a history, and its type is a
// history device.
private boolean isStationNode(javax.baja.nav.BINavNode n)
{
  if (n == null || idOf(n) != null) return false;
  return n.getClass().getName().indexOf("Device") >= 0;
}

private int countStations(javax.baja.nav.BINavNode[] nodes)
{
  int c = 0;
  for (int i = 0; nodes != null && i < nodes.length; i++) if (isStationNode(nodes[i])) c++;
  return c;
}

private boolean stationWanted(String station, java.util.ArrayList pats)
{
  if (pats == null) return true;
  for (int i = 0; i < pats.size(); i++)
    if (wildcardMatch(station, (String) pats.get(i))) return true;
  return false;
}

// Station patterns the lines name, so only those stations are listed;
// null when an item has no station (it can match any station).
private java.util.ArrayList neededStations(String spec)
{
  java.util.ArrayList pats = new java.util.ArrayList();
  String building = null;
  String[] lines = spec.split("\r\n|\n|\r");
  for (int li = 0; li < lines.length; li++)
  {
    String line = lines[li].trim();
    if (line.length() == 0 || line.startsWith("#")) continue;
    String b = buildingValue(line);
    if (b != null)
    {
      building = stationPattern(b);
      if (building != null && !pats.contains(building)) pats.add(building);
      continue;
    }
    int colon = line.indexOf(':');
    if (colon < 0) continue;
    String[] items = line.substring(colon + 1).split(",");
    for (int i = 0; i < items.length; i++)
    {
      String it = withBuilding(items[i], building).trim();
      int eq = it.indexOf('=');
      if (eq > 0) it = it.substring(eq + 1).trim();
      if (it.length() == 0) continue;
      if (it.indexOf('/') > 0) it = "/" + it;
      if (!it.startsWith("/")) return null;
      String st = stationOf(it).replace("{unit}", "*");
      if (st.length() == 0) return null;
      if (!pats.contains(st)) pats.add(st);
    }
  }
  return pats;
}

private void collectIds(Object node, java.util.ArrayList out, java.util.HashSet seen, int depth)
{
  if (depth > 0)
  {
    String id = idOf(node);
    if (id != null && id.startsWith("/") && id.indexOf('/', 1) > 0)
    {
      if (seen.add(id)) out.add(id);
      return;
    }
  }
  if (depth >= 3 || !(node instanceof javax.baja.nav.BINavNode)) return;
  javax.baja.nav.BINavNode[] kids = ((javax.baja.nav.BINavNode) node).getNavChildren();
  for (int i = 0; kids != null && i < kids.length; i++) collectIds(kids[i], out, seen, depth + 1);
}

private String idOf(Object o)
{
  if (o == null) return null;
  if (o instanceof javax.baja.history.BHistoryId) return o.toString();
  if (o instanceof javax.baja.history.BIHistory)
  {
    Object id = ((javax.baja.history.BIHistory) o).getId();
    return (id == null) ? null : id.toString();
  }
  try
  {
    Object id = call(o, "getId", NO_ARGS);
    if (id instanceof javax.baja.history.BHistoryId) return id.toString();
  }
  catch (Exception ignore) { }
  return null;
}

private Object historyOf(Object conn, String id) throws Exception
{
  Object h = call(conn, "getHistory", new Object[]{ javax.baja.history.BHistoryId.make(id) });
  if (h == null) throw new Exception("history not found: " + id);
  return h;
}

// Type, logging, units and first record of a history, into c.
private void describe(Object conn, Object h, Col c)
{
  try
  {
    Object cfg = call(h, "getConfig", NO_ARGS);
    if (cfg instanceof javax.baja.sys.BComplex)
    {
      javax.baja.sys.BComplex k = (javax.baja.sys.BComplex) cfg;
      String rt = strOfValue(valueOf(k, "recordType")).toLowerCase();
      if (rt.indexOf("numeric") >= 0) c.kind = "N";
      else if (rt.indexOf("boolean") >= 0) c.kind = "B";
      else if (rt.indexOf("enum") >= 0) c.kind = "E";
      else if (rt.indexOf("string") >= 0) c.kind = "S";

      javax.baja.sys.BValue in = valueOf(k, "interval");
      if (in != null)
      {
        boolean irregular;
        try { irregular = ((Boolean) call(in, "isIrregular", NO_ARGS)).booleanValue(); }
        catch (Exception e) { irregular = in.toString().toLowerCase().indexOf("irregular") >= 0; }
        c.cov = irregular;
        c.logging = irregular ? "COV" : in.toString();
      }

      javax.baja.sys.BValue fv = valueOf(k, "valueFacets");
      if (fv instanceof javax.baja.sys.BFacets)
      {
        Object u = ((javax.baja.sys.BFacets) fv).get("units");
        if (u != null)
        {
          try { c.units = trimOr((String) call(u, "getSymbol", NO_ARGS), ""); }
          catch (Exception e) { c.units = ""; }
          if (c.units.equalsIgnoreCase("null")) c.units = "";
        }
      }
    }
  }
  catch (Exception ignore) { }
  try { c.firstEver = millisOf(call(conn, "getFirstTimestamp", new Object[]{ h })); }
  catch (Exception ignore) { }
}

// CSV text with a UTF-8 byte-order mark in front, so Excel reads the file
// as UTF-8 (otherwise it shows °C as Â°C).
private String withBom(String csv)
{
  return "\uFEFF" + csv;
}

private String kindName(String k)
{
  if (k.equals("N")) return "numeric";
  if (k.equals("B")) return "boolean";
  if (k.equals("E")) return "enum";
  if (k.equals("S")) return "string";
  return "?";
}

// Records from..to (timeQuery; scan + filter if the database has none).
private Object openCursor(Object conn, Object h, long from, long to) throws Exception
{
  Object r;
  try
  {
    r = call(conn, "timeQuery", new Object[]{ h, BAbsTime.make(from), BAbsTime.make(to) });
  }
  catch (NoSuchMethodException e)
  {
    r = call(conn, "scan", new Object[]{ h });
  }
  if (r == null) throw new Exception("the history database returned no records table");
  if (publicMethod(r.getClass(), "next", NO_ARGS) != null) return r;   // already a cursor
  return call(r, "cursor", NO_ARGS);
}

private long millisOf(Object o)
{
  if (o instanceof BAbsTime) return ((BAbsTime) o).getMillis();
  return -1;
}

private String strOfValue(javax.baja.sys.BValue v)
{
  return (v == null) ? "" : v.toString();
}

// Text of an enum (its tag) or string value, null when there is none.
private String textOf(javax.baja.sys.BValue v)
{
  if (v == null) return null;
  if (v instanceof javax.baja.status.BStatusValue)
    v = ((javax.baja.status.BStatusValue) v).getValueValue();
  if (v instanceof BDynamicEnum) return enumTag((BDynamicEnum) v);
  if (v instanceof javax.baja.sys.BEnum) return ((javax.baja.sys.BEnum) v).getTag();
  return v.toString();
}

// ----------------------------------------------------
// Reading one column
// ----------------------------------------------------

private void readCol(Object conn, Col c, long start, long end, long iv, int n, boolean skipBad)
  throws Exception
{
  Object h = historyOf(conn, c.id);
  describe(conn, h, c);
  long from = c.cov ? addDays(start, -COV_LOOKBACK_DAYS) : start;
  Object cur = openCursor(conn, h, from, end);
  try
  {
    java.lang.reflect.Method mNext = publicMethod(cur.getClass(), "next", NO_ARGS);
    java.lang.reflect.Method mGet = publicMethod(cur.getClass(), "get", NO_ARGS);
    if (mNext == null || mGet == null) throw new Exception("records cursor has no next() / get()");
    long curTs = Long.MIN_VALUE;
    double curV = Double.NaN;
    String curT = null;
    int k = 0;
    while (((Boolean) mNext.invoke(cur, NO_ARGS)).booleanValue())
    {
      if ((++k & 0x3fff) == 0) checkCancel();
      Object o = mGet.invoke(cur, NO_ARGS);
      if (!(o instanceof javax.baja.sys.BComplex)) continue;
      javax.baja.sys.BComplex rec = (javax.baja.sys.BComplex) o;
      long ts = millisOf(valueOf(rec, "timestamp"));
      if (ts < 0 || ts < from) continue;
      if (ts >= end) break;

      javax.baja.sys.BValue st = valueOf(rec, "status");
      boolean good = !(st instanceof javax.baja.status.BStatus) ||
                     ((javax.baja.status.BStatus) st).isValid();
      javax.baja.sys.BValue v = valueOf(rec, "value");
      if (c.kind.length() == 0 && v != null)
        c.kind = (v instanceof javax.baja.sys.BBoolean) ? "B"
               : (!Double.isNaN(numberOf(v)) && !(v instanceof javax.baja.sys.BEnum)) ? "N"
               : (v instanceof javax.baja.sys.BEnum) ? "E" : "S";
      boolean numeric = c.kind.equals("N") || c.kind.equals("B");
      double num = Double.NaN;
      String txt = null;
      if (good || !skipBad)
      {
        if (numeric) num = numberOf(v);
        else txt = textOf(v);
      }
      if (ts >= start)
      {
        c.records++;
        if (!good) c.bad++;
        if (c.first < 0) c.first = ts;
        c.last = ts;
      }
      if (c.cov)
      {
        spread(c, curTs, ts, curV, curT, start, end, iv, n);
        curTs = ts;
        curV = num;
        curT = txt;
      }
      else if (ts >= start && (!Double.isNaN(num) || txt != null))
        put(c, (int) ((ts - start) / iv), num, txt, 1.0, n);
    }
    if (c.cov && curTs != Long.MIN_VALUE) spread(c, curTs, end, curV, curT, start, end, iv, n);
  }
  finally
  {
    closeQuietly(cur);
  }
}

// COV: the value v / t holds from a to b - share it over the rows it covers,
// weighted by the time it held in each.
private void spread(Col c, long a, long b, double v, String t,
                    long start, long end, long iv, int n)
{
  if (a == Long.MIN_VALUE || (Double.isNaN(v) && t == null)) return;
  if (a < start) a = start;
  if (b > end) b = end;
  if (a >= b) return;
  int first = (int) ((a - start) / iv);
  int last = (int) ((b - 1 - start) / iv);
  for (int i = first; i <= last && i < n; i++)
  {
    long s = Math.max(a, start + i * iv);
    long e = Math.min(b, start + (i + 1) * iv);
    if (e > s) put(c, i, v, t, (double) (e - s), n);
  }
}

// Adds a value to row i with weight w (1 per sample, ms held for COV).
private void put(Col c, int i, double v, String t, double w, int n)
{
  if (i < 0 || i >= n) return;
  if (c.kind.equals("E") || c.kind.equals("S"))
  {
    if (t == null) return;
    if (c.text == null) c.text = new String[n];
    c.text[i] = t;                   // time order: the last one wins
    return;
  }
  if (Double.isNaN(v)) return;
  if (c.sum == null)
  {
    c.sum = new double[n];
    c.wt = new double[n];
    c.min = new double[n];
    c.max = new double[n];
    c.lastV = new double[n];
  }
  if (c.wt[i] == 0)
  {
    c.min[i] = v;
    c.max[i] = v;
  }
  else
  {
    if (v < c.min[i]) c.min[i] = v;
    if (v > c.max[i]) c.max[i] = v;
  }
  c.sum[i] += v * w;
  c.wt[i] += w;
  c.lastV[i] = v;
}

// Rolls the read arrays up into the column's result, notes what it holds.
private void finishCol(Col c, int n, String rollup)
{
  c.filled = 0;
  if (c.kind.equals("E") || c.kind.equals("S"))
  {
    for (int i = 0; c.text != null && i < n; i++) if (c.text[i] != null) c.filled++;
  }
  else
  {
    c.out = new double[n];
    for (int i = 0; i < n; i++)
    {
      if (c.wt == null || c.wt[i] == 0) { c.out[i] = Double.NaN; continue; }
      c.filled++;
      if (rollup.equals("Last")) c.out[i] = c.lastV[i];
      else if (rollup.equals("Min")) c.out[i] = c.min[i];
      else if (rollup.equals("Max")) c.out[i] = c.max[i];
      else c.out[i] = c.sum[i] / c.wt[i];
    }
    c.sum = c.wt = c.min = c.max = c.lastV = null;
  }
}

// What a reader should know about a column. dataRead: after an export
// (NO DATA is only known then).
private String colNote(Col c, long start, boolean dataRead)
{
  StringBuffer b = new StringBuffer();
  if (dataRead && c.filled == 0) b.append("NO DATA in the window");
  if (c.firstEver > start)
  {
    if (b.length() > 0) b.append("; ");
    b.append("history starts ").append(stamp(c.firstEver))
     .append(", after the window start - capacity too small?");
  }
  if (c.bad > 0)
  {
    if (b.length() > 0) b.append("; ");
    b.append(c.bad).append(" bad-status records left out");
  }
  if (c.cov)
  {
    if (b.length() > 0) b.append("; ");
    b.append("COV - value held between changes");
  }
  return b.toString();
}

// Notes that count as a warning in the final status.
private boolean isWarning(String note)
{
  return note.indexOf("NO DATA") >= 0 || note.indexOf("history starts") >= 0 ||
         note.indexOf("FAILED") >= 0 || note.indexOf("CAN'T OPEN") >= 0 ||
         note.indexOf("EMPTY") >= 0;
}

private String summaryRow(Col c, String fileName, long start, int n, long iv)
{
  if (!c.note.startsWith("READ FAILED")) c.note = colNote(c, start, true);
  String note = c.note;
  String pct = (n == 0) ? "" : numFormat().format(Math.round(c.filled * 1000.0 / n) / 10.0);
  return csvEscape(fileName) + "," + csvEscape(c.label) + "," + csvEscape(c.id) + ","
       + kindName(c.kind) + "," + csvEscape(c.logging) + "," + csvEscape(c.units) + ","
       + c.records + "," + c.bad + "," + csvEscape(stamp(c.first)) + ","
       + csvEscape(stamp(c.last)) + "," + c.filled + "," + n + "," + pct + ","
       + csvEscape(note);
}

private String dryRow(Object conn, Col c, String fileName, long start)
{
  String records = "", first = "", last = "", covers = "", note = "";
  try
  {
    Object h = historyOf(conn, c.id);
    describe(conn, h, c);
    try { records = String.valueOf(call(conn, "getRecordCount", new Object[]{ h })); }
    catch (Exception e) { records = "?"; }
    long l = -1;
    try { l = millisOf(call(conn, "getLastTimestamp", new Object[]{ h })); }
    catch (Exception ignore) { }
    first = stamp(c.firstEver);
    last = stamp(l);
    if (c.firstEver < 0) covers = "?";
    else covers = (c.firstEver <= start) ? "yes" : "NO";
    note = colNote(c, start, false);
    if (records.equals("0")) note = (note.length() == 0) ? "EMPTY history" : "EMPTY history; " + note;
    c.note = note;
  }
  catch (Exception e)
  {
    note = "CAN'T OPEN: " + describeException(e);
    c.note = note;
  }
  return csvEscape(fileName) + "," + csvEscape(c.label) + "," + csvEscape(c.id) + ","
       + kindName(c.kind) + "," + csvEscape(c.logging) + "," + csvEscape(c.units) + ","
       + records + "," + csvEscape(first) + "," + csvEscape(last) + "," + covers + ","
       + csvEscape(note);
}

// ----------------------------------------------------
// Data file
// ----------------------------------------------------

private String dataCsv(Group g, long start, int n, long iv)
{
  java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm");
  java.text.DecimalFormat num = numFormat();
  StringBuffer sb = new StringBuffer((int) Math.min(8000000L, (long) n * (18 + 8 * g.cols.size())));
  sb.append("timestamp");
  for (int k = 0; k < g.cols.size(); k++)
  {
    Col c = (Col) g.cols.get(k);
    String h = c.label + (c.units.length() > 0 ? " (" + c.units + ")" : "");
    sb.append(',').append(csvEscape(h));
  }
  sb.append('\n');
  for (int i = 0; i < n; i++)
  {
    sb.append(iso.format(new java.util.Date(start + i * iv)));
    for (int k = 0; k < g.cols.size(); k++)
    {
      Col c = (Col) g.cols.get(k);
      sb.append(',');
      if (c.out != null && !Double.isNaN(c.out[i])) sb.append(num.format(c.out[i]));
      else if (c.text != null && c.text[i] != null) sb.append(csvEscape(c.text[i]));
    }
    sb.append('\n');
  }
  return sb.toString();
}

// Up to 3 decimals, no trailing zeros, always a '.' decimal point.
private java.text.DecimalFormat numFormat()
{
  return new java.text.DecimalFormat("0.###",
    java.text.DecimalFormatSymbols.getInstance(java.util.Locale.US));
}

// ----------------------------------------------------
// List Histories
// ----------------------------------------------------

private String listHistories() throws Exception
{
  String folder = ordSlot("outputFolder", DEFAULT_FOLDER);
  Object conn = openConnection();
  try
  {
    String[] ids = historyIds(conn, null, "LIST");
    StringBuffer csv = new StringBuffer(
      "historyId,station,name,type,logging,units,records,firstRecord,lastRecord\n");
    for (int i = 0; i < ids.length; i++)
    {
      if ((i & 63) == 0)
      {
        checkCancel();
        progress("LIST - " + (i + 1) + " of " + ids.length + ": " + ids[i]);
      }
      Col c = new Col();
      c.id = ids[i];
      String records = "", last = "";
      try
      {
        Object h = historyOf(conn, c.id);
        describe(conn, h, c);
        try { records = String.valueOf(call(conn, "getRecordCount", new Object[]{ h })); }
        catch (Exception e) { records = "?"; }
        try { last = stamp(millisOf(call(conn, "getLastTimestamp", new Object[]{ h }))); }
        catch (Exception ignore) { }
      }
      catch (Exception e)
      {
        records = "CAN'T OPEN";
      }
      csv.append(csvEscape(c.id)).append(',').append(csvEscape(stationOf(c.id).replace("/", "")))
         .append(',').append(csvEscape(nameOf(c.id))).append(',').append(kindName(c.kind))
         .append(',').append(csvEscape(c.logging)).append(',').append(csvEscape(c.units))
         .append(',').append(records).append(',').append(csvEscape(stamp(c.firstEver)))
         .append(',').append(csvEscape(last)).append('\n');
    }
    java.io.File f = resolveOutputFile(folder, LOG_TAG + "_List.csv", true);
    if (f == null) return "FAILED - outputFolder: " + lastPathError;
    writeTextFile(f, withBom(csv.toString()));
    pruneRunFiles(f);
    return "LIST DONE - " + ids.length + " histories -> " + f.getName() + " in " + folder;
  }
  finally
  {
    closeQuietly(conn);
  }
}

// ----------------------------------------------------
// Reflection (history database classes differ between builds)
// ----------------------------------------------------

// Calls target's public method by name with args (matched by count and
// type), found on a public class or interface so the station's security
// manager allows it. NoSuchMethodException when there is none.
private Object call(Object target, String name, Object[] args) throws Exception
{
  if (target == null) throw new NoSuchMethodException(name + " on null");
  java.lang.reflect.Method m = publicMethod(target.getClass(), name, args);
  if (m == null) throw new NoSuchMethodException(target.getClass().getName() + "." + name);
  try { return m.invoke(target, args); }
  catch (java.lang.reflect.InvocationTargetException e)
  {
    Throwable t = e.getCause();
    if (t instanceof Exception) throw (Exception) t;
    throw e;
  }
}

// Lookups found so far (class + method + argument types -> Method).
private final java.util.HashMap methodCache = new java.util.HashMap();

private java.lang.reflect.Method publicMethod(Class c, String name, Object[] args)
{
  StringBuffer key = new StringBuffer(c.getName()).append('#').append(name);
  for (int i = 0; i < args.length; i++)
    key.append('#').append(args[i] == null ? "null" : args[i].getClass().getName());
  String k = key.toString();
  synchronized (methodCache)
  {
    if (methodCache.containsKey(k)) return (java.lang.reflect.Method) methodCache.get(k);
  }
  java.lang.reflect.Method m = findPublicMethod(c, name, args);
  synchronized (methodCache)
  {
    methodCache.put(k, m);
  }
  return m;
}

private java.lang.reflect.Method findPublicMethod(Class c, String name, Object[] args)
{
  java.util.ArrayList todo = new java.util.ArrayList();
  todo.add(c);
  for (int q = 0; q < todo.size(); q++)
  {
    Class k = (Class) todo.get(q);
    if (java.lang.reflect.Modifier.isPublic(k.getModifiers()))
    {
      java.lang.reflect.Method[] ms = k.getMethods();
      for (int i = 0; i < ms.length; i++)
        if (ms[i].getName().equals(name) && fits(ms[i], args) &&
            java.lang.reflect.Modifier.isPublic(ms[i].getDeclaringClass().getModifiers()))
          return ms[i];
    }
    Class sup = k.getSuperclass();
    if (sup != null && !todo.contains(sup)) todo.add(sup);
    Class[] is = k.getInterfaces();
    for (int i = 0; i < is.length; i++) if (!todo.contains(is[i])) todo.add(is[i]);
  }
  return null;
}

private boolean fits(java.lang.reflect.Method m, Object[] args)
{
  Class[] p = m.getParameterTypes();
  if (p.length != args.length) return false;
  for (int i = 0; i < p.length; i++)
    if (args[i] != null && !p[i].isPrimitive() && !p[i].isInstance(args[i])) return false;
  return true;
}

private void closeQuietly(Object o)
{
  try { call(o, "close", NO_ARGS); }
  catch (Throwable ignore) { }
}

// ============================================ COMMON (sync_common.py) ===
private String lastPathError = null;

private String now()
{
  return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
    .format(new java.util.Date());
}

// Readable reason from an exception - never empty or "null". Unwraps
// reflection wrappers so the real cause shows.
private String describeException(Throwable t)
{
  if (t == null) return "unknown error";
  while (t instanceof java.lang.reflect.InvocationTargetException && t.getCause() != null)
    t = t.getCause();

  StringBuilder sb = new StringBuilder();
  String cls = t.getClass().getSimpleName();
  String msg = t.getMessage();

  if (msg != null && msg.trim().length() > 0)
    sb.append(cls).append(": ").append(msg.trim());
  else
    sb.append(cls).append(" (no detail message)");

  Throwable cause = t.getCause();
  if (cause != null && cause != t)
  {
    sb.append(" [cause: ").append(cause.getClass().getSimpleName());
    String cmsg = cause.getMessage();
    if (cmsg != null && cmsg.trim().length() > 0)
      sb.append(": ").append(cmsg.trim());
    sb.append("]");
  }
  return sb.toString();
}

// Reflection-based setter for the version slot - no hard dependency on the
// generated setVersion() signature.
private void updateVersion()
{
  try
  {
    java.lang.reflect.Method m = this.getClass().getMethod(
      "setVersion", new Class[]{ String.class });
    m.invoke(this, new Object[]{ VERSION });
  }
  catch (Exception ignore)
  {
    try
    {
      java.lang.reflect.Method m = this.getClass().getMethod(
        "setVersion", new Class[]{ javax.baja.sys.BString.class });
      m.invoke(this, new Object[]{ javax.baja.sys.BString.make(VERSION) });
    }
    catch (Exception ignore2) {}
  }
}

// Same pattern for the quickGuide slot.
private void updateQuickGuide()
{
  try
  {
    java.lang.reflect.Method m = this.getClass().getMethod(
      "setQuickGuide", new Class[]{ String.class });
    m.invoke(this, new Object[]{ QUICK_GUIDE });
  }
  catch (Exception ignore)
  {
    try
    {
      java.lang.reflect.Method m = this.getClass().getMethod(
        "setQuickGuide", new Class[]{ javax.baja.sys.BString.class });
      m.invoke(this, new Object[]{ javax.baja.sys.BString.make(QUICK_GUIDE) });
    }
    catch (Exception ignore2) {}
  }
}

// A baja:Ord slot as text, or def when the slot is missing, null or blank.
private String ordSlot(String slot, String def)
{
  try
  {
    Object o = get(slot);
    if (o instanceof javax.baja.naming.BOrd)
    {
      javax.baja.naming.BOrd ord = (javax.baja.naming.BOrd) o;
      String s = ord.toString().trim();
      if (!ord.isNull() && s.length() > 0 && !s.equals("null")) return s;
    }
  }
  catch (Exception ignore) {}
  return def;
}

// A baja:Integer slot, or def when the slot is missing or unreadable.
private int intSlot(String slot, int def)
{
  try
  {
    Object o = get(slot);
    if (o instanceof javax.baja.sys.BInteger)
      return ((javax.baja.sys.BInteger) o).getInt();
  }
  catch (Exception ignore) {}
  return def;
}

// "file:^logs/x.log", "^logs/x.log", "logs/x.log", "local:|file:^logs/x.log"
// -> a file under the station home. Anything that resolves outside the
// station home is refused (null) - see sandboxToStationHome().
private java.io.File resolveToFile(String pathOrOrd)
{
  lastPathError = null;
  if (pathOrOrd == null) return null;
  String p = pathOrOrd.trim();
  if (p.length() == 0) return null;

  // "local:|file:^x" / "station:|file:^x" -> "file:^x"
  int bar = p.lastIndexOf('|');
  if (bar >= 0 && p.substring(bar + 1).trim().startsWith("file:"))
    p = p.substring(bar + 1).trim();

  if (p.startsWith("file:")) p = p.substring(5);

  // "^" = relative to the station home
  boolean stationRelative = false;
  if (p.startsWith("^"))
  {
    stationRelative = true;
    p = p.substring(1);
    while (p.startsWith("/") || p.startsWith("\\")) p = p.substring(1);
  }

  java.io.File f = new java.io.File(p);
  if (stationRelative || !f.isAbsolute())
    f = new java.io.File(javax.baja.sys.Sys.getStationHome(), p);

  return sandboxToStationHome(f, pathOrOrd);
}

// Canonicalizes f and checks it is inside the station home, so neither an
// absolute path nor "../" can reach the wider file system. On refusal: null,
// lastPathError set, and the reason goes to status and the App Director.
private java.io.File sandboxToStationHome(java.io.File f, String original)
{
  String msg;
  try
  {
    java.io.File home = javax.baja.sys.Sys.getStationHome().getCanonicalFile();
    java.io.File canon = f.getCanonicalFile();
    if (canon.equals(home) ||
        canon.getPath().startsWith(home.getPath() + java.io.File.separator))
      return canon;
    msg = "PATH REFUSED: '" + original + "' is outside the station folder";
  }
  catch (Exception e)
  {
    msg = "PATH ERROR: could not check '" + original + "' - " + e.getMessage();
  }
  lastPathError = msg;
  setStatus("[" + now() + "] " + msg);
  log.warning("[" + LOG_TAG + "] " + msg);
  return null;
}

private void appendLine(String filePath, String line)
{
  java.io.BufferedWriter bw = null;
  try
  {
    java.io.File file = resolveToFile(filePath);
    if (file == null) return;

    java.io.File parent = file.getParentFile();
    if (parent != null && !parent.exists()) parent.mkdirs();

    // append=true creates the file if it does not exist yet
    bw = new java.io.BufferedWriter(new java.io.OutputStreamWriter(
      new java.io.FileOutputStream(file, true), "UTF-8"));
    bw.write(line);
    bw.newLine();
  }
  catch (Exception e)
  {
    setStatus("[" + now() + "] FILE ERROR: " + e.getMessage());
  }
  finally
  {
    if (bw != null) try { bw.close(); } catch (Exception ignore) {}
  }
}

private void clearFile(String filePath)
{
  java.io.FileOutputStream fos = null;
  try
  {
    java.io.File file = resolveToFile(filePath);
    if (file == null) return;

    java.io.File parent = file.getParentFile();
    if (parent != null && !parent.exists()) parent.mkdirs();

    // append=false truncates if it exists, creates if it doesn't
    fos = new java.io.FileOutputStream(file, false);
  }
  catch (Exception e)
  {
    setStatus("[" + now() + "] CLEAR ERROR: " + e.getMessage());
  }
  finally
  {
    if (fos != null) try { fos.close(); } catch (Exception ignore) {}
  }
}

// "<dir>/name.ext" -> "<dir>/name_yyyy-MM-dd_HH-mm-ss.ext"
private String buildTimestampedArchivePath(String filePath)
{
  String ts = new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss")
    .format(new java.util.Date());

  int slashIdx = Math.max(filePath.lastIndexOf('/'), filePath.lastIndexOf('\\'));
  int dotIdx = filePath.lastIndexOf('.');

  if (dotIdx > slashIdx)
    return filePath.substring(0, dotIdx) + "_" + ts + filePath.substring(dotIdx);
  return filePath + "_" + ts;
}

// Moves the active file to its timestamped archive name (rename, or copy +
// truncate if rename fails). Empty or missing files are left alone.
private void archiveFile(String activePath, String label)
{
  try
  {
    java.io.File activeFile = resolveToFile(activePath);
    if (activeFile == null || !activeFile.exists() || activeFile.length() == 0)
      return;

    String archivePath = buildTimestampedArchivePath(activePath);
    java.io.File archiveFile = resolveToFile(archivePath);
    if (archiveFile == null) return;

    java.io.File parent = archiveFile.getParentFile();
    if (parent != null && !parent.exists()) parent.mkdirs();

    if (!activeFile.renameTo(archiveFile))
    {
      java.io.FileInputStream  fis = null;
      java.io.FileOutputStream fos = null;
      try
      {
        fis = new java.io.FileInputStream(activeFile);
        fos = new java.io.FileOutputStream(archiveFile, false);
        byte[] buf = new byte[8192];
        int n;
        while ((n = fis.read(buf)) > 0) fos.write(buf, 0, n);
      }
      finally
      {
        if (fis != null) try { fis.close(); } catch (Exception ignore) {}
        if (fos != null) try { fos.close(); } catch (Exception ignore) {}
      }
      clearFile(activePath);
    }
  }
  catch (Exception e)
  {
    writeToLog(label + " ARCHIVE ERROR: " + e.getMessage());
  }
}

// Deletes the oldest <name>_yyyy-MM-dd_HH-mm-ss.<ext> archives of activePath
// beyond maxArchives. 0 or negative = keep all.
private void pruneArchives(String activePath)
{
  try
  {
    java.io.File activeFile = resolveToFile(activePath);
    if (activeFile == null) return;

    String fileName = activeFile.getName();
    int dotIdx = fileName.lastIndexOf('.');
    String stem = (dotIdx > 0) ? fileName.substring(0, dotIdx) : fileName;
    String ext  = (dotIdx > 0) ? fileName.substring(dotIdx) : "";
    pruneArchiveFiles(activeFile.getParentFile(), stem, ext);
  }
  catch (Exception e)
  {
    writeToLog("PRUNE EXCEPTION on " + activePath + " - " + e.getMessage());
  }
}

// Deletes the oldest <stem>_yyyy-MM-dd_HH-mm-ss<ext> files in dir beyond
// maxArchives. 0 or negative = keep all.
private void pruneArchiveFiles(java.io.File parent, String stem, String ext)
{
  try
  {
    int max = resolveMaxArchives();
    if (max <= 0) return;
    if (parent == null || !parent.isDirectory()) return;
    int expectedLen = stem.length() + 1 + 19 + ext.length();

    java.io.File[] listed = parent.listFiles();
    if (listed == null) return;

    java.util.ArrayList names = new java.util.ArrayList();
    for (int i = 0; i < listed.length; i++)
    {
      java.io.File f = listed[i];
      if (!f.isFile()) continue;
      String n = f.getName();
      if (n.length() != expectedLen) continue;
      if (!n.startsWith(stem + "_")) continue;
      if (ext.length() > 0 && !n.endsWith(ext)) continue;
      if (n.equals(stem + ext)) continue;            // never the active file
      names.add(n);
    }
    if (names.size() <= max) return;

    String[] sorted = new String[names.size()];
    for (int i = 0; i < sorted.length; i++) sorted[i] = (String) names.get(i);
    java.util.Arrays.sort(sorted);                   // timestamp order

    int toDelete = sorted.length - max;
    for (int i = 0; i < toDelete; i++)
    {
      java.io.File f = new java.io.File(parent, sorted[i]);
      try
      {
        if (f.delete()) writeToLog("PRUNED archive: " + sorted[i]);
        else            writeToLog("PRUNE WARN: could not delete " + sorted[i]);
      }
      catch (Exception e)
      {
        writeToLog("PRUNE ERROR: " + sorted[i] + " - " + e.getMessage());
      }
    }
  }
  catch (Exception e)
  {
    writeToLog("PRUNE EXCEPTION in " + parent + " - " + e.getMessage());
  }
}

// An output slot that may name a file or a folder (csvFile, configFile...).
// Folder = an existing folder, a path ending in / or \, or a last part with
// no dot (file:^reports). In a folder the file is defaultName, or with
// timestamped = true <stem>_yyyy-MM-dd_HH-mm-ss<ext> (one per run - prune
// with pruneArchiveFiles). Null if refused (lastPathError says why).
private java.io.File resolveOutputFile(String pathOrOrd, String defaultName,
                                       boolean timestamped)
{
  java.io.File f = resolveToFile(pathOrOrd);
  if (f == null) return null;
  String p = pathOrOrd.trim();
  boolean isDir = p.endsWith("/") || p.endsWith("\\") || f.isDirectory() ||
                  f.getName().indexOf('.') < 0;
  if (!isDir) return f;
  String name = timestamped ? buildTimestampedArchivePath(defaultName) : defaultName;
  return new java.io.File(f, name);
}

// Writes text to f (UTF-8, overwrites), creating the folder if needed.
// Get f from resolveToFile / resolveOutputFile so it is station-home only.
private void writeTextFile(java.io.File f, String text) throws Exception
{
  java.io.File parent = f.getParentFile();
  if (parent != null && !parent.exists()) parent.mkdirs();
  java.io.FileOutputStream os = new java.io.FileOutputStream(f, false);
  try { os.write(text.getBytes("UTF-8")); }
  finally { os.close(); }
}

// After writing a per-run file from resolveOutputFile(..., true): if its
// name is <stem>_yyyy-MM-dd_HH-mm-ss<ext>, keep only the newest maxArchives
// of that stem in its folder. A fixed file name is left alone.
// No regex: the AX JACE compiler (J2ME) has no java.util.regex.
private void pruneRunFiles(java.io.File written)
{
  if (written == null) return;
  String n = written.getName();
  int dot = n.lastIndexOf('.');
  String ext = dot >= 0 ? n.substring(dot) : "";
  String base = dot >= 0 ? n.substring(0, dot) : n;
  String stamp = "_dddd-dd-dd_dd-dd-dd";              // d = digit
  if (base.length() <= stamp.length()) return;
  String tail = base.substring(base.length() - stamp.length());
  for (int i = 0; i < stamp.length(); i++)
  {
    char want = stamp.charAt(i);
    char c = tail.charAt(i);
    if (want == 'd' ? (c < '0' || c > '9') : c != want) return;
  }
  pruneArchiveFiles(written.getParentFile(),
                    base.substring(0, base.length() - stamp.length()), ext);
}

private void archiveAndPrune(String activePath, String label)
{
  archiveFile(activePath, label);
  pruneArchives(activePath);
}

private String resolveLogPath()
{
  return ordSlot("logFilePath", "file:^logs/" + LOG_TAG + ".log");
}

private int resolveMaxArchives()
{
  return intSlot("maxArchives", 10);
}

private void writeToLog(String message)
{
  appendLine(resolveLogPath(), "[" + now() + "] " + message);
}

// Log file + Application Director in one call.
private void logInfo(String message)
{
  log.info("[" + LOG_TAG + "] " + message);
  writeToLog(message);
}

private void logWarn(String message)
{
  log.warning("[" + LOG_TAG + "] " + message);
  writeToLog(message);
}

private void logError(String message)
{
  log.severe("[" + LOG_TAG + "] " + message);
  writeToLog(message);
}

// status slot + App Director + log file in one call: "[time] message".
private void reportInfo(String message)
{
  setStatus("[" + now() + "] " + message);
  logInfo(message);
}

private void reportWarn(String message)
{
  setStatus("[" + now() + "] " + message);
  logWarn(message);
}

private void reportError(String message)
{
  setStatus("[" + now() + "] " + message);
  logError(message);
}

// One CSV field. Quotes when needed, and guards text that a spreadsheet
// would run as a formula (= + - @ first) with a leading apostrophe.
// Numbers such as -0.27 are left as numbers.
private String csvEscape(String s)
{
  if (s == null) s = "";
  if (s.length() > 0 && "=+-@\t\r".indexOf(s.charAt(0)) >= 0 && !looksNumeric(s))
    s = "'" + s;
  if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 ||
      s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0)
    return '"' + s.replace("\"", "\"\"") + '"';
  return s;
}

private boolean looksNumeric(String s)
{
  try
  {
    Double.parseDouble(s.trim());
    return true;
  }
  catch (Exception e)
  {
    return false;
  }
}

// Quote-aware CSV row parser ("a, ""b"", c" style). Fields are trimmed.
private String[] parseCsvRow(String line)
{
  if (line == null) return new String[0];
  java.util.ArrayList fields = new java.util.ArrayList();
  StringBuffer cur = new StringBuffer();
  boolean inQuote = false;
  int n = line.length();
  for (int i = 0; i < n; i++)
  {
    char c = line.charAt(i);
    if (inQuote)
    {
      if (c == '"')
      {
        if (i + 1 < n && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
        else inQuote = false;
      }
      else cur.append(c);
    }
    else
    {
      if (c == ',')
      {
        fields.add(cur.toString());
        cur.setLength(0);
      }
      else if (c == '"' && cur.length() == 0) inQuote = true;
      else cur.append(c);
    }
  }
  fields.add(cur.toString());
  String[] out = new String[fields.size()];
  for (int i = 0; i < fields.size(); i++) out[i] = ((String) fields.get(i)).trim();
  return out;
}

// ----------------------------------------------------
// Helpers
// ----------------------------------------------------
private String normalizeOrd(String ordStr)
{
  if (ordStr == null) return ordStr;
  ordStr = escapeSlotNames(ordStr.trim());
  if (ordStr.equals("/") || ordStr.equals("slot:/")) return "station:|slot:/";
  if (ordStr.startsWith("slot:/") && !ordStr.startsWith("station:|"))
    return "station:|" + ordStr;
  return ordStr;
}

// Escape every slot name in the slot: part(s) of an ord. Other ord
// parts (station:, bql:, file:, h:, ...) are returned unchanged.
private String escapeSlotNames(String ord)
{
  if (ord == null || ord.indexOf("slot:") < 0) return ord;
  StringBuffer out = new StringBuffer();
  int start = 0;
  int n = ord.length();
  for (int i = 0; i <= n; i++)
  {
    if (i == n || ord.charAt(i) == '|')
    {
      String part = ord.substring(start, i);
      if (part.startsWith("slot:"))
        out.append("slot:").append(escapeSlotPath(part.substring(5)));
      else
        out.append(part);
      if (i < n) out.append('|');
      start = i + 1;
    }
  }
  return out.toString();
}

// Escape each '/'-separated name in a slot path, keeping the slashes.
private String escapeSlotPath(String path)
{
  StringBuffer out = new StringBuffer();
  int start = 0;
  int n = path.length();
  for (int i = 0; i <= n; i++)
  {
    if (i == n || path.charAt(i) == '/')
    {
      out.append(escapeSlotName(path.substring(start, i)));
      if (i < n) out.append('/');
      start = i + 1;
    }
  }
  return out.toString();
}

// Escape one slot name. Letters always pass; digits and '_' pass except
// as the first character; a valid existing escape ($xx / $uxxxx) is
// copied through; everything else becomes $xx (or $uxxxx above 0xff).
private String escapeSlotName(String name)
{
  if (name.length() == 0) return name;
  StringBuffer sb = new StringBuffer();
  int n = name.length();
  int i = 0;
  while (i < n)
  {
    char c = name.charAt(i);
    boolean first = (i == 0);

    if (c == '$')
    {
      int len = escapeLengthAt(name, i);
      if (len > 0)
      {
        sb.append(name.substring(i, i + len));
        i += len;
        continue;
      }
    }

    boolean letter = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    boolean digit  = (c >= '0' && c <= '9');
    if (letter || (!first && (digit || c == '_')))
      sb.append(c);
    else if (c <= 0xff)
      sb.append('$').append(hex(c, 2));
    else
      sb.append("$u").append(hex(c, 4));
    i++;
  }
  return sb.toString();
}

// Length of a valid escape starting at name[i] ('$'): 6 for $uxxxx,
// 3 for $xx, 0 if what follows isn't a valid escape.
private int escapeLengthAt(String name, int i)
{
  int n = name.length();
  if (i + 5 < n && name.charAt(i + 1) == 'u' &&
      isHex(name.charAt(i + 2)) && isHex(name.charAt(i + 3)) &&
      isHex(name.charAt(i + 4)) && isHex(name.charAt(i + 5)))
    return 6;
  if (i + 2 < n && isHex(name.charAt(i + 1)) && isHex(name.charAt(i + 2)))
    return 3;
  return 0;
}

private boolean isHex(char c)
{
  return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') ||
         (c >= 'A' && c <= 'F');
}

// Lowercase hex of c, zero-padded to width digits.
private String hex(char c, int width)
{
  String h = Integer.toHexString(c);
  StringBuffer sb = new StringBuffer();
  for (int i = h.length(); i < width; i++) sb.append('0');
  return sb.append(h).toString();
}

// Slot path or ord -> the component there (null if it doesn't resolve to
// a component). Accepts "/a/b", "slot:/a/b", "station:|slot:/a/b"; names
// are escaped as normalizeOrd() does.
private javax.baja.sys.BComponent compAt(String path)
{
  if (path == null) return null;
  if (path.startsWith("/")) path = "slot:" + path;
  try
  {
    Object o = javax.baja.naming.BOrd.make(normalizeOrd(path)).resolve().get();
    if (o instanceof javax.baja.sys.BComponent) return (javax.baja.sys.BComponent) o;
  }
  catch (Throwable ignore) {}
  return null;
}

// Text of a station file named by an ord (file:^Csv/x.csv, local:|file:^..., or
// ^Csv/x.csv). Read through the station's own file space, so nothing outside
// the station can be read. A UTF-8 byte-order mark (Excel's "CSV UTF-8") is
// dropped. Throws with a plain message: not found, a folder, or too big.
private String readOrdText(String ord, int maxBytes) throws Exception
{
  String o = (ord == null) ? "" : ord.trim();
  if (o.length() == 0) throw new java.io.IOException("no file given");
  if (o.startsWith("^")) o = "file:" + o;
  Object f = null;
  try { f = javax.baja.naming.BOrd.make(o).resolve().get(); }
  catch (Exception e) { throw new java.io.IOException("file not found: " + ord); }
  if (!(f instanceof javax.baja.file.BIFile))
    throw new java.io.IOException("not a file: " + ord);
  javax.baja.file.BIFile bf = (javax.baja.file.BIFile) f;
  if (bf.isDirectory()) throw new java.io.IOException("that is a folder, not a file: " + ord);
  if (bf.getSize() > maxBytes)
    throw new java.io.IOException("file is bigger than " + (maxBytes / 1024) + " KB: " + ord);
  java.io.InputStream in = bf.getInputStream();
  try
  {
    java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
    byte[] b = new byte[8192];
    int n;
    while ((n = in.read(b)) > 0)
    {
      if (buf.size() + n > maxBytes)
        throw new java.io.IOException("file is bigger than " + (maxBytes / 1024) + " KB: " + ord);
      buf.write(b, 0, n);
    }
    String s = new String(buf.toByteArray(), "UTF-8");
    if (s.length() > 0 && s.charAt(0) == '\uFEFF') s = s.substring(1);
    return s;
  }
  finally
  {
    try { in.close(); } catch (Exception ignore) {}
  }
}

// Drop-down slot (baja:DynamicEnum) whose choices come from the code, so
// the slot needs no range facet. Call from onStart / started:
//   BDynamicEnum e = enumWithChoices(getMethod(), METHODS, 0);
//   if (e != null) setMethod(e);
// Keeps the current choice when its name is in tags (any case), else
// picks tags[def]. Returns null when the value already has exactly this
// list and choice (nothing to set).
private BDynamicEnum enumWithChoices(BDynamicEnum cur, String[] tags, int def)
{
  int[] ords = new int[tags.length];
  for (int i = 0; i < tags.length; i++) ords[i] = i;
  BEnumRange want = BEnumRange.make(ords, tags);
  String now = enumTag(cur);
  int sel = def;
  for (int i = 0; i < tags.length; i++)
    if (tags[i].equalsIgnoreCase(now)) { sel = i; break; }
  if (cur != null && cur.getOrdinal() == sel && want.equals(cur.getRange())) return null;
  return BDynamicEnum.make(sel, want);
}

// Name of the selected choice ("" when there is no value).
private String enumTag(BDynamicEnum e)
{
  if (e == null) return "";
  try { return e.getTag(); }
  catch (Throwable t) { return String.valueOf(e.getOrdinal()); }
}

// Puts this program's dynamic slots in the order a user should read them on
// the property sheet. Call from onStart:  orderSlots(SLOT_ORDER);
// Names not on this program are skipped; slots not listed keep their current
// order after the listed ones. Does nothing when the order is already right,
// so it is safe on every start (a copied or upgraded object gets sorted too).
private void orderSlots(String[] names)
{
  try
  {
    javax.baja.sys.BComponent c = getComponent();
    javax.baja.sys.Property[] cur = c.getDynamicPropertiesArray();
    java.util.ArrayList out = new java.util.ArrayList();
    for (int i = 0; i < names.length; i++)
      for (int k = 0; k < cur.length; k++)
        if (cur[k].getName().equals(names[i]) && !out.contains(cur[k]))
          out.add(cur[k]);
    for (int k = 0; k < cur.length; k++)
      if (!out.contains(cur[k])) out.add(cur[k]);
    boolean same = true;
    for (int k = 0; k < cur.length; k++)
      if (out.get(k) != cur[k]) { same = false; break; }
    if (same) return;
    javax.baja.sys.Property[] order = new javax.baja.sys.Property[out.size()];
    for (int k = 0; k < order.length; k++) order[k] = (javax.baja.sys.Property) out.get(k);
    c.reorder(order);
  }
  catch (Throwable ignore) {}
}

// rootOrd slot -> roots (BComponents). A component is one root (the caller
// walks its subtree); a BQL / NEQL query gives one root per row.
// Returns null on success, or the reason for status.
private String resolveRoots(java.util.ArrayList roots) throws Exception
{
  Object v = get("rootOrd");
  if (!(v instanceof javax.baja.naming.BOrd) ||
      ((javax.baja.naming.BOrd) v).isNull() ||
      v.toString().trim().length() == 0)
    return "Root Location or BQL not set";

  Object o = ((javax.baja.naming.BOrd) v).resolve(getComponent()).get();
  if (o instanceof javax.baja.sys.BComponent)
  {
    roots.add(o);
    return null;
  }

  // BQL / NEQL result table, walked via reflection so no
  // javax.baja.collection import is needed.
  try
  {
    java.lang.reflect.Method cursorMethod = o.getClass().getMethod("cursor", new Class[0]);
    Object cursor = cursorMethod.invoke(o, new Object[0]);
    java.lang.reflect.Method nextMethod  = cursor.getClass().getMethod("next", new Class[0]);
    java.lang.reflect.Method getMethod   = cursor.getClass().getMethod("get", new Class[0]);
    java.lang.reflect.Method closeMethod = cursor.getClass().getMethod("close", new Class[0]);
    try
    {
      while (((Boolean) nextMethod.invoke(cursor, new Object[0])).booleanValue())
      {
        Object row = getMethod.invoke(cursor, new Object[0]);
        if (row instanceof javax.baja.sys.BComponent) roots.add(row);
      }
    }
    finally { closeMethod.invoke(cursor, new Object[0]); }
  }
  catch (Exception e)
  {
    return "Root Location resolved to " + o.getClass().getName()
         + " (not a component or query): " + describeException(e);
  }

  if (roots.isEmpty()) return "Root Location query returned no components";
  return null;
}

// Writes an output slot by name without depending on generated setters.
// A missing / wrong-type slot is added to `missing` (shown in status).
private void setOut(String name, javax.baja.sys.BValue v, StringBuffer missing)
{
  try
  {
    javax.baja.sys.BComponent me = getComponent();
    javax.baja.sys.Slot s = me.getSlot(name);
    if (s != null && s.isProperty())
    {
      me.set(s.asProperty(), v);
      return;
    }
  }
  catch (Throwable e) { }
  if (missing.length() > 0) missing.append(", ");
  missing.append(name);
}

// s trimmed, or def when s is null or blank.
private String trimOr(String s, String def)
{
  if (s == null) return def;
  String t = s.trim();
  return (t.length() == 0) ? def : t;
}

// Name against a wildcard pattern, not case-sensitive. * = any run of
// characters (none included). No * = the whole name must match.
//   Boiler     only Boiler
//   Boiler*    starts with Boiler
//   *Boiler    ends with Boiler
//   *Boiler*   has Boiler anywhere
private boolean wildcardMatch(String name, String pattern)
{
  String t = (name == null) ? "" : name.toLowerCase();
  String p = (pattern == null) ? "" : pattern.trim().toLowerCase();
  int ti = 0, pi = 0, star = -1, mark = 0;
  while (ti < t.length())
  {
    if (pi < p.length() && p.charAt(pi) != '*' && p.charAt(pi) == t.charAt(ti))
    {
      ti++;
      pi++;
    }
    else if (pi < p.length() && p.charAt(pi) == '*')
    {
      star = pi++;
      mark = ti;
    }
    else if (star >= 0)
    {
      pi = star + 1;
      ti = ++mark;
    }
    else return false;
  }
  while (pi < p.length() && p.charAt(pi) == '*') pi++;
  return pi == p.length();
}

// Name against a comma list of wildcard patterns (wildcardMatch). Blank
// list = every name matches.
private boolean nameMatches(String name, String patterns)
{
  if (patterns == null || patterns.trim().length() == 0) return true;
  String rest = patterns;
  while (rest.length() > 0)
  {
    int comma = rest.indexOf(',');
    String one = (comma < 0) ? rest : rest.substring(0, comma);
    rest = (comma < 0) ? "" : rest.substring(comma + 1);
    if (one.trim().length() > 0 && wildcardMatch(name, one)) return true;
  }
  return false;
}

// Prints c's properties into sb, down to maxDepth. Long values are cut at
// 160 characters, more than 80 properties at a level and more than 20
// child components at depth > 2 are cut short.
private void dumpProps(StringBuffer sb, javax.baja.sys.BComplex c, int depth, int maxDepth)
{
  if (c == null) return;
  javax.baja.sys.Property[] props = c.getPropertiesArray();
  int comps = 0;
  for (int i = 0; i < props.length; i++)
  {
    if (i >= 80)
    {
      dumpLine(sb, pad(depth) + "... " + (props.length - 80) + " more properties");
      break;
    }
    javax.baja.sys.Property p = props[i];
    javax.baja.sys.BValue v = null;
    try { v = c.get(p); } catch (Exception e) { }
    String head = pad(depth) + p.getName() + " [" + (v == null ? "null" : typeOf(v)) + "] " +
      flagText(c, p);
    if (v instanceof javax.baja.sys.BComponent)
    {
      javax.baja.sys.BComponent k = (javax.baja.sys.BComponent) v;
      if (++comps > 20 && depth > 2)
      {
        if (comps == 21) dumpLine(sb, pad(depth) + "... more components not printed");
        continue;
      }
      String t = typeOf(k);
      if (k.getSlot("proxyExt") != null || t.indexOf("Folder") >= 0 ||
          (t.indexOf("Device") >= 0 && t.indexOf("Local") < 0 && t.indexOf("Ext") < 0 &&
           t.indexOf("Object") < 0))
      { dumpLine(sb, head + " (not expanded)"); continue; }
      if (depth >= maxDepth) { dumpLine(sb, head + " (depth limit)"); continue; }
      dumpLine(sb, head);
      dumpProps(sb, k, depth + 1, maxDepth);
    }
    else if (v instanceof javax.baja.sys.BComplex)
    {
      dumpLine(sb, head + " = " + clip(String.valueOf(v)));
      if (depth < maxDepth) dumpProps(sb, (javax.baja.sys.BComplex) v, depth + 1, maxDepth);
    }
    else dumpLine(sb, head + " = " + clip(String.valueOf(v)));
  }
  try
  {
    javax.baja.sys.Action[] acts = c.getActionsArray();
    if (acts.length > 0)
    {
      StringBuffer a = new StringBuffer();
      for (int i = 0; i < acts.length; i++)
      {
        if (i > 0) a.append(", ");
        a.append(acts[i].getName());
      }
      dumpLine(sb, pad(depth) + "actions: " + a);
    }
  }
  catch (Exception e) { }
}

// Section title in a dump.
private void dumpSection(StringBuffer sb, String title)
{
  dumpLine(sb, "");
  dumpLine(sb, "==============================================================================");
  dumpLine(sb, title);
  dumpLine(sb, "==============================================================================");
}

// One line of a dump (CRLF, so the file opens cleanly in Notepad).
private void dumpLine(StringBuffer sb, String s)
{
  sb.append(s).append("\r\n");
}

// f h r t s o flags of a property, "-" for none.
private String flagText(javax.baja.sys.BComplex c, javax.baja.sys.Property p)
{
  int fl = 0;
  try { fl = c.getFlags(p); } catch (Exception e) { }
  StringBuffer b = new StringBuffer();
  if (p.isFrozen()) b.append('f');
  if ((fl & javax.baja.sys.Flags.HIDDEN)    != 0) b.append('h');
  if ((fl & javax.baja.sys.Flags.READONLY)  != 0) b.append('r');
  if ((fl & javax.baja.sys.Flags.TRANSIENT) != 0) b.append('t');
  if ((fl & javax.baja.sys.Flags.SUMMARY)   != 0) b.append('s');
  if ((fl & javax.baja.sys.Flags.OPERATOR)  != 0) b.append('o');
  return b.length() == 0 ? "-" : b.toString();
}

// "module:Type" of a Baja object (class name otherwise).
private String typeOf(Object o)
{
  if (o instanceof javax.baja.sys.BObject)
    return ((javax.baja.sys.BObject) o).getType().toString();
  return o == null ? "null" : o.getClass().getName();
}

// Slot path of a component (its name if it has none).
private String pathOf(javax.baja.sys.BComponent c)
{
  try
  {
    Object sp = c.getSlotPath();
    if (sp != null) return sp.toString();
  }
  catch (Exception e) { }
  return c.getName();
}

// One line, at most 160 characters.
private String clip(String s)
{
  if (s == null) return "null";
  s = s.replace('\n', ' ').replace('\r', ' ');
  return s.length() <= 160 ? s : s.substring(0, 160) + "...";
}

// Two spaces per level.
private String pad(int depth)
{
  StringBuffer b = new StringBuffer();
  for (int i = 0; i < depth; i++) b.append("  ");
  return b.toString();
}

// First property of c whose name contains part (any case) holding a complex.
private javax.baja.sys.BComplex childByName(javax.baja.sys.BComplex c, String part)
{
  javax.baja.sys.Property[] props = c.getPropertiesArray();
  for (int i = 0; i < props.length; i++)
  {
    if (props[i].getName().toLowerCase().indexOf(part) < 0) continue;
    javax.baja.sys.BValue v = c.get(props[i]);
    if (v instanceof javax.baja.sys.BComplex) return (javax.baja.sys.BComplex) v;
  }
  return null;
}

// Name of the property of parent that holds child, "?" if none.
private String slotNameOf(javax.baja.sys.BComplex parent, javax.baja.sys.BComplex child)
{
  javax.baja.sys.Property[] props = parent.getPropertiesArray();
  for (int i = 0; i < props.length; i++)
    if (parent.get(props[i]) == child) return props[i].getName();
  return "?";
}

// A property's value by name, or null when there is no such property.
private javax.baja.sys.BValue valueOf(javax.baja.sys.BComplex c, String slot)
{
  try
  {
    javax.baja.sys.Slot s = c.getSlot(slot);
    if (s != null && s.isProperty()) return c.get(s.asProperty());
  }
  catch (Exception ignore) { }
  return null;
}

// A Boolean property by name, def if missing or not a Boolean.
private boolean boolOf(javax.baja.sys.BComplex c, String slot, boolean def)
{
  javax.baja.sys.BValue v = valueOf(c, slot);
  if (v instanceof javax.baja.sys.BBoolean) return ((javax.baja.sys.BBoolean) v).getBoolean();
  return def;
}

// Natural compare: digit runs compare as numbers (leading zeros ignored),
// everything else case-insensitive. Like compareTo: < 0, 0, > 0.
private int naturalCompare(String a, String b)
{
  int i = 0, j = 0, na = a.length(), nb = b.length();
  while (i < na && j < nb)
  {
    char ca = a.charAt(i), cb = b.charAt(j);
    if (Character.isDigit(ca) && Character.isDigit(cb))
    {
      while (i < na && a.charAt(i) == '0') i++;
      while (j < nb && b.charAt(j) == '0') j++;
      int di = i, dj = j;
      while (i < na && Character.isDigit(a.charAt(i))) i++;
      while (j < nb && Character.isDigit(b.charAt(j))) j++;
      if (i - di != j - dj) return (i - di) - (j - dj);
      for (int k = 0; k < i - di; k++)
      {
        int d = a.charAt(di + k) - b.charAt(dj + k);
        if (d != 0) return d;
      }
    }
    else
    {
      int d = Character.toLowerCase(ca) - Character.toLowerCase(cb);
      if (d != 0) return d;
      i++; j++;
    }
  }
  if (na - i != nb - j) return (na - i) - (nb - j);
  return a.compareTo(b);
}

// The indexes of keys in natural order (stable).
private int[] naturalOrder(String[] keys)
{
  int[] idx = new int[keys.length];
  for (int i = 0; i < idx.length; i++) idx[i] = i;
  for (int i = 1; i < idx.length; i++)
  {
    int v = idx[i], k = i - 1;
    while (k >= 0 && naturalCompare(keys[idx[k]], keys[v]) > 0) { idx[k + 1] = idx[k]; k--; }
    idx[k + 1] = v;
  }
  return idx;
}

// Word-wraps text at width characters (existing line breaks kept; a word
// longer than width is cut). Lines after the first are indented 2 spaces, so
// a multiLine String field needs no side scroll.
private String wrapText(String text, int width)
{
  if (text == null) return "";
  StringBuffer out = new StringBuffer();
  int start = 0;
  while (start <= text.length())
  {
    int nl = text.indexOf('\n', start);
    String rest = (nl < 0) ? text.substring(start) : text.substring(start, nl);
    if (start > 0) out.append('\n');
    start = (nl < 0) ? text.length() + 1 : nl + 1;
    boolean first = true;
    while (true)
    {
      int w = first ? width : width - 2;
      if (!first) out.append('\n').append("  ");
      if (rest.length() <= w) { out.append(rest); break; }
      int cut = rest.lastIndexOf(' ', w);
      if (cut <= 0) cut = w;
      out.append(rest.substring(0, cut));
      rest = rest.substring(cut).trim();
      first = false;
      if (rest.length() == 0) break;
    }
  }
  return out.toString();
}

// A status message wrapped for a multiLine status field: the timestamp that
// reportInfo / reportWarn / reportError put in front still fits on line 1.
private String fitStatus(String message)
{
  return wrapText(message, 76);
}

// Adds a timestamped, word-wrapped line to the statusWindow slot (a multiLine
// String), keeping the newest 40 lines. Needs search (setOut) and inspect.
private void addStatusLine(String line)
{
  javax.baja.sys.BValue v = valueOf(getComponent(), "statusWindow");
  String prior = (v == null) ? "" : v.toString();
  String text = (prior.length() == 0 ? "" : prior + "\n")
              + wrapText("[" + now() + "] " + line, 118);
  int lines = 0;
  int pos = text.length();
  while (true)
  {
    int nl = text.lastIndexOf('\n', pos - 1);
    lines++;
    if (nl < 0) break;
    if (lines == 40) { text = text.substring(nl + 1); break; }
    pos = nl;
  }
  setOut("statusWindow", javax.baja.sys.BString.make(text), new StringBuffer());
}

// A value as a number: numbers as they are, true / false as 1 / 0, an enum
// as its ordinal, a status value by its value. NaN if none of those.
private double numberOf(javax.baja.sys.BValue v)
{
  if (v instanceof javax.baja.status.BStatusValue)
    v = ((javax.baja.status.BStatusValue) v).getValueValue();
  if (v instanceof javax.baja.sys.BDouble) return ((javax.baja.sys.BDouble) v).getDouble();
  if (v instanceof javax.baja.sys.BFloat) return ((javax.baja.sys.BFloat) v).getFloat();
  if (v instanceof javax.baja.sys.BInteger) return ((javax.baja.sys.BInteger) v).getInt();
  if (v instanceof javax.baja.sys.BLong) return ((javax.baja.sys.BLong) v).getLong();
  if (v instanceof javax.baja.sys.BBoolean) return ((javax.baja.sys.BBoolean) v).getBoolean() ? 1 : 0;
  if (v instanceof javax.baja.sys.BEnum) return ((javax.baja.sys.BEnum) v).getOrdinal();
  return Double.NaN;
}
