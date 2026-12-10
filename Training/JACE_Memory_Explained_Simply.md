# JACE Memory and Java Heap, Explained Simply

*A plain-language guide to the memory inside a JACE, what fills it up, and how to
fix a "Station running low on Java heap" warning.*

---

## The Teacher's Desk

Remember the teacher (the **JACE**) and her classroom full of students (the
**controllers**)? To do her job, the teacher works at a **desk**.

The desk is the JACE's **memory** (RAM). Everything the teacher is working on right
now has to fit on that desk.

The desk has one big problem: **it can never get bigger.** It's bolted to the floor.
If the teacher wants more room for one thing, she has to take room away from
something else.

> **On the station:** a JACE has a fixed amount of RAM (a JACE 8000 has about 1 GB
> in total). Part of it goes to the operating system and the platform. The rest is
> split between the station's memory areas below.

## The parts of the desk

The desk is split into areas, and each area has its own job.

| Desk area | What's on it | Station name |
|---|---|---|
| **The big work space** | One paper for every student, every note, every list she's working with | **Java heap** |
| **The book shelf** | The instruction books that tell her *how* to do things | **Metaspace** |
| **The sticky notes** | Shortcuts for jobs she does over and over | **Code Cache** |
| **The quick tray** | A tray she uses like a small filing drawer | **RAM Disk** |

The **filing cabinet down the hall** is not part of the desk. That's where old
papers get saved (histories, alarms, backups). It's the JACE's **storage card**,
not its memory.

> **On the station:** the NRE memory configuration shows the split, for example
> **Heap 384, Meta 128, Ram Disk 0, Code Cache 32** (MB). The Heap is the one the
> yellow "Station running low on Java heap" warning is about. A full storage card
> is a different problem.

### The big work space (Java heap)

This is where almost everything lives while the station runs:

- a paper for **every point, device, folder, link and extension**
- every **page someone has open** (a graphic, a wire sheet, a big table)
- every **answer to a question** someone asked (a BQL query, a discover, a report)
- everything a **Program Object** is holding on to

### The book shelf (Metaspace)

Every **module** (driver, service, tool) is an instruction book. The more books,
the fuller the shelf. If the shelf overflows, the teacher can't even start the day:
**the station may not boot, or it keeps restarting.**

### The sticky notes (Code Cache)

When the teacher does the same job a lot, she writes a shortcut on a sticky note
so she can do it faster next time. If she runs out of sticky notes, nothing breaks,
but **she slows down** because she has to do everything the long way.

### The quick tray (RAM Disk)

A pretend drawer made out of desk space. It's fast, but every bit of it is desk
space she can't use for anything else. On many JACEs it's set to **0**.

---

## The janitor (garbage collection)

All day, the teacher puts papers on her desk. When she's done with a paper, she
doesn't put it away herself. A **janitor** comes by and throws out every paper
that **nobody is using anymore**.

The janitor will **never** throw out a paper that someone is still holding, even
if they forgot they're holding it.

So a healthy desk looks like this:

> **fills up → janitor cleans → fills up → janitor cleans**

That up-and-down pattern (a **sawtooth**) is **normal**. A desk that's busy is fine.

## When the desk is almost full

The warning you see means the desk is nearly covered **even after the janitor
cleans**. Then:

1. The janitor has to come back again and again, and the teacher stops teaching
   while he works. **The station gets slow.** Polls run late, graphics lag.
2. If there's still no room, papers start falling on the floor. **The station can
   crash and restart.**

> **On the station:** this shows up as the yellow low-heap warning, then a slow
> station, then possibly an `OutOfMemoryError` and a restart.

### How to tell what's wrong

Look at the desk **right after the janitor cleans**. That's the number that matters.

| What you see | What it means |
|---|---|
| Desk gets cleaned back to about the same spot every time | **Normal.** Nothing to fix. |
| Desk is a little messier after **every** clean | Someone is **keeping papers forever** (a **leak**). |
| Desk is almost full even right after a clean | **Too much work for this desk.** |

> **On the station:** check **Heap Used** against **Heap Max** in the Station
> Summary (or the station's Resource Manager) a few times over a few hours. The
> lowest readings are the "after the janitor" number.

---

## What fills the desk, and how to fix it

### 1. Too many students' papers

Every point, history, alarm extension and link is a paper. Big stations slowly
fill the desk.

**Fix:** only keep papers for students you actually need.

> **On the station:**
>
> - Don't bring in every object a device has. Add only the points you need.
> - Delete proxy points nobody uses.
> - Remove history and alarm extensions from points nobody looks at.

### 2. Giant handouts

Someone asks the teacher a huge question, like *"Tell me about every kid in the
whole school."* The whole answer has to sit on her desk at once.

**Fix:** ask smaller questions, and put the answer away when you're done.

> **On the station:**
>
> - **Discover one device at a time.** A big discover table in the Point Manager
>   sits on the heap while it's open. Close it when you're finished.
> - Point BQL queries at one folder or device, not the whole station.
> - Keep history and alarm queries to a short date range.
> - Don't build huge CSV exports or reports on the JACE. Let the Supervisor do it.

### 3. Too many people watching

Every time someone opens a page, the teacher keeps those students' papers out on
her desk so the page stays up to date. Ten people watching ten big pages means
ten piles of papers.

**Fix:** close what you're not looking at, and don't make things watch forever.

> **On the station:**
>
> - Close Px graphics, wire sheets and big property sheets when you're done.
> - Watch out for logic that links to or watches **every** point all the time.
>   In one station, a test program that ran every second on every VAV and held its
>   links all year was removed, and that helped clear the low-heap warning.

### 4. Hoarding papers (leaks)

A helper keeps every paper "just in case" and never lets go. The janitor isn't
allowed to touch them. Every day the pile gets taller, until the desk is full.

This is the one that sneaks up on you. The station is fine for days, then the
warning shows up.

**Fix:** only keep what you need, and let go when you're done.

> **On the station (Program Objects):**
>
> - **Lists that only grow:** cap them, or clear them when the job's done.
> - **Status logs that grow forever:** keep only the last few hundred lines.
> - **Watching or leasing points:** stop when the job is done, and in `onStop()`.
> - **Timers (Clock tickets):** cancel them in `onStop()`.
> - **Big CSV files:** read them one line at a time instead of all at once.
> - **Deleted components:** don't keep holding on to them in a variable.

### 5. Too many instruction books

Every module installed on the JACE is a book on the shelf, even if the teacher
never opens it.

**Fix:** take the books you don't use off the shelf.

> **On the station:** remove modules the JACE doesn't use (drivers for protocols
> that aren't on site, for example). A full Metaspace shows up as a station that
> won't boot or keeps restarting, not as the heap warning.

### 6. The desk is split the wrong way

Maybe the work space is too small and the book shelf has lots of empty room.
You can move the divider. But the desk never gets bigger, so whatever you give
one area, you take from another.

**Fix:** move the divider carefully, or give some work to someone else.

> **On the station:**
>
> - Adjust the NRE memory configuration **one change at a time**, reboot, and
>   check it. Too much heap can starve Metaspace or the operating system.
> - If there's no room left to move, **share the work:** let the Supervisor hold
>   histories, graphics and reports, or split devices across two JACEs.

---

## Quick words

| Word | In the classroom | On the station |
|---|---|---|
| RAM / memory | The teacher's desk | The JACE's working memory. Fixed size. |
| Java heap | The big work space | Points, components, open views, query results, Program Object data |
| Metaspace | The book shelf | Loaded modules and code. Overflow = won't boot. |
| Code Cache | The sticky notes | Compiled shortcuts. Full = slower, not broken. |
| RAM Disk | The quick tray | A drive made of memory. Often 0. |
| Storage | The filing cabinet down the hall | The storage card: histories, alarms, backups |
| Garbage collection | The janitor | Frees memory nobody is using |
| Sawtooth | Fill up, clean, fill up, clean | Normal heap pattern |
| Leak | Hoarding papers | Memory something holds on to and never lets go |
| Low heap warning | Desk almost covered | Heap still nearly full after garbage collection |
