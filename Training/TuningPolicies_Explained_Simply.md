# Tuning Policies and Timings, Explained Simply

*A plain-language guide to how a Niagara station talks to its BACnet controllers,
and why tests have to wait.*

---

## The Teacher and the Classroom

Picture a teacher in a big classroom full of students.

- The **teacher** is the **JACE**.
- The **students** are the **controllers** (one in each VAV, AHU and so on).

The teacher needs to know what every student is doing. So she walks around the room
and asks them one at a time: *"What's your temperature? Is your fan on?"*

## Polling: the walk-around

**Polling** is that walk-around. One full lap of the room is the **poll cycle**.

In a small class the lap is quick. In a huge class it takes a long time.

> **On the station:** the Poll Service on the BACnet network shows how long a lap
> takes (**Normal Cycle Time**) and how hard the teacher is working (**Busy Time**).

## Tuning policies: the teacher's lists

**Tuning policies** are the teacher's lists of who to check, and how often.

| List | What it means | Use it for |
|---|---|---|
| **Fast** | "Check these kids every lap." | Only the really important stuff. |
| **Normal** | "Check these kids often." | Most points. |
| **Slow** | "These kids rarely change. Check them now and then." | Setpoints, settings, things that hardly move. |

If you put everyone on the fast list, the teacher never gets a break and every lap
gets slower. So only the kids who really need it go on the fast list.

## Slow answers hurt everyone

If a student takes forever to answer, or never answers at all (a **timeout**), the
teacher stands there waiting while everyone else waits too.

Fixing those slow kids makes the whole lap faster for the whole class.

> **On the station:** dead devices, points that don't exist, and long timeouts all
> stretch the poll cycle. Disable what's dead, fix what's wrong.

## Hand-raising (COV)

**COV** (Change of Value) is when a kid raises their hand as soon as something
changes, so the teacher doesn't have to keep asking.

It's great when it works. Some kids forget to raise their hand, though, so the
teacher can't always trust it.

## Giving instructions (writes)

A **write** is when the teacher tells a kid, *"Set your temperature to 21."*

- **Write On Start:** some kids forget everything after a nap (a **power cycle**).
  So when they wake up, the teacher reminds them.
- **Min Write Time:** the teacher doesn't repeat herself too quickly. Nagging just
  clogs up the room.

## Why tests need to wait

Say you tell a kid, *"Open your window."* Two things have to happen before you know
it worked:

1. The kid has to actually open it. That takes time (**settling**).
2. The teacher has to come back around on her lap to see it (**one poll cycle**).

So the wait is:

> **one lap + time to do it + a little extra**

If the teacher walks by and the window is already open, the test **passes early**.
If it still isn't open after the full wait, something's wrong with that kid's window.

> **On the station:** this is why AutoTest's stage times are set from the Poll
> Service's Normal Cycle Time. On a 10-minute poll, a stage needs about 15 minutes.

---

## Quick words

| Word | In the classroom | On the station |
|---|---|---|
| JACE | The teacher | The controller that talks to all the devices |
| Controller | A student | A VAV, AHU or other BACnet device |
| Poll cycle | One lap of the room | Normal Cycle Time on the Poll Service |
| Tuning policy | The teacher's lists | Fast / Normal / Slow, set on each point |
| Timeout | A kid who won't answer | A device that doesn't reply in time |
| COV | Raising a hand | The device reports changes by itself |
| Write | Giving an instruction | Commanding a point |
| Settling | Time to do the job | Damper, valve or airflow catching up |
