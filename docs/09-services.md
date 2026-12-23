# 09. Services: background, foreground, bound

A **service** is an Android component that does work **without a screen**. This chapter explains the three ways to use one, each with a small working example in this app.

Everything is **simulated**. No service touches a real vehicle.

**Contents:** [1. Overview](#1-the-three-types-at-a-glance) · [2. Try it](#2-try-it) · [3. Architecture](#3-architecture) · [4. Background](#4-background-service-selfcheckservice) · [5. Foreground](#5-foreground-service-precoolingservice) · [6. Bound](#6-bound-service-cabinsensorservice) · [7. Lifecycles compared](#7-lifecycles-compared) · [8. Which one to use](#8-which-one-should-i-use) · [9. In a car](#9-services-in-a-car) · [10. Tests](#10-tests) · [11. Common mistakes](#11-common-mistakes) · [12. Exercises](#12-exercises)

---

## 1. The three types at a glance

| | Background | Foreground | Bound |
|---|---|---|---|
| **Idea** | Do a short job, then stop | Do a longer job the user knows about | Offer functions to a client |
| **C++ comparison** | A worker you launch and forget | The same, with a permanent status light | A server object that clients hold a handle to |
| **Class here** | `SelfCheckService` | `PreCoolingService` | `CabinSensorService` |
| **Example job** | Check fan, compressor, filter | Cool the cabin from 35°C to 22°C | Report the cabin temperature |
| **Started with** | `startService()` | `startForegroundService()`, then `startForeground()` | `bindService()` |
| **Ends when** | It calls `stopSelf()`, or someone calls `stopService()` | Same | The last client unbinds |
| **Notification** | No | **Required** | No |
| **App leaves the screen** | May be stopped after a few minutes | Keeps running | Here: the screen unbinds, so it ends |
| **Result goes back** | No direct channel | No direct channel | Direct function calls and flows |

Two facts that surprise most beginners:

1. **A service is not a thread.** Its callbacks run on the **main thread**, the one that draws the UI. Slow work must be moved to another thread by you.
2. **A service is not a process.** It runs inside the app's process unless the manifest says otherwise.

"Started" and "bound" are the two real mechanisms. "Foreground" is a **state** that a started service enters by showing a notification.

---

## 2. Try it

The app now has a second launcher icon, **Service Lab**. You can also open it with:

```bash
adb -s <serial> shell am start --user current -n com.example.climate/.ui.services.ServiceDemoActivity
```

The lower half of the screen shows every lifecycle callback live, **newest line at the top**, with the thread name in brackets. The same lines are in Logcat:

```bash
adb -s <serial> logcat -s ServiceDemo
```

| Experiment | What to look for |
|---|---|
| Tap **Start self-check** twice, quickly | One `onCreate`, two `onStartCommand`. The checks run on a `DefaultDispatcher-worker` thread, not on `main` |
| Tap **Start self-check**, then **Stop** after one second | `onDestroy`, and no more `OK` lines: the work was cancelled |
| Tap **Start pre-cooling**, then press Home | The notification keeps counting down |
| Tap **Stop pre-cooling** in the notification | `action=...STOP_PRECOOLING`, then `onDestroy` |
| Tap **Bind** while pre-cooling runs | The temperature on the screen drops once per second |
| Tap **Bind**, then press Home | `unbindService()`, `onUnbind`, `onDestroy` |

---

## 3. Architecture

Arrows mean "uses".

```mermaid
flowchart TD
    subgraph UI["ui/services"]
        ACT["ServiceDemoActivity<br/>calls start / stop / bind"]
        SCR["ServiceDemoScreen<br/>draws state, reports taps"]
    end
    subgraph SVC["service"]
        CONN["CabinSensorConnection<br/>client side of the binding"]
        BG["SelfCheckService<br/>BACKGROUND"]
        FG["PreCoolingService<br/>FOREGROUND"]
        BD["CabinSensorService<br/>BOUND"]
        CABIN[("SimulatedCabin<br/>StateFlow temperature")]
        LOG[("ServiceLog<br/>StateFlow lines")]
    end
    NOTIF["Notification"]

    ACT --> SCR
    ACT -- "startService" --> BG
    ACT -- "startForegroundService" --> FG
    ACT --> CONN
    CONN -- "bindService" --> BD
    SCR -- "temperature, resetCabin()" --> BD
    SCR -- "collects" --> LOG
    FG -- "lowers temperature" --> CABIN
    BD -- "reads, resets" --> CABIN
    FG --> NOTIF
    BG -- "writes" --> LOG
    FG -- "writes" --> LOG
    BD -- "writes" --> LOG
```

| File | Role |
|---|---|
| `service/SelfCheckService.kt` | Background service |
| `service/PreCoolingService.kt` | Foreground service with notification |
| `service/CabinSensorService.kt` | Bound service and its `LocalBinder` |
| `service/CabinSensorConnection.kt` | Binds, unbinds, holds the service while connected |
| `service/SimulatedCabin.kt` | The fake cabin, shared by two services |
| `service/ServiceLog.kt` | Collects lifecycle lines for the screen |
| `ui/services/ServiceDemoActivity.kt` | Starts, stops and binds |
| `ui/services/ServiceDemoScreen.kt` | The Compose UI |

**Why is there no ViewModel?** Starting and binding need a `Context`, which a ViewModel should not hold. The state (log, temperature) already lives outside the Activity, so it survives a day/night switch without one.

**Why does the climate screen not change?** The cabin here is separate from `ClimateRepository`, so chapters 02 to 08 stay valid. Exercise 4 connects them.

### Declaring services in the manifest

Every service must be declared. An undeclared one does not start.

📄 `app/src/main/AndroidManifest.xml`
```xml
        <!-- exported="false": other apps cannot start or bind these services -->
        <service
            android:name=".service.SelfCheckService"
            android:exported="false" />
```

---

## 4. Background service: `SelfCheckService`

Use it for a **short** job that the user does not need to watch.

### Sequence: one request

```mermaid
sequenceDiagram
    actor User
    participant A as ServiceDemoActivity
    participant OS as Android system
    participant S as SelfCheckService<br/>(main thread)
    participant W as Worker thread

    User->>A: tap "Start self-check"
    A->>OS: startService(intent)
    OS-->>A: returns at once
    OS->>S: onCreate()
    OS->>S: onStartCommand(startId = 1)
    S->>W: launch coroutine
    S-->>OS: return START_NOT_STICKY
    Note over S: main thread is free again
    loop fan, compressor, filter
        W->>W: check, 1 second each
    end
    W-->>S: back on the main thread
    S->>OS: stopSelfResult(1) = true
    OS->>S: onDestroy()
```

### The code

📄 `app/src/main/java/com/example/climate/service/SelfCheckService.kt`
```kotlin
        // onStartCommand runs on the main thread: start the work and return at once
        scope.launch {
            queue.withLock { runSelfCheck(startId) }
            // Stops the service only if startId is the newest request.
            // Plain stopSelf() here would kill requests that are still waiting.
            val stopping = stopSelfResult(startId)
            ServiceLog.add(NAME, "stopSelfResult($startId) = $stopping")
        }
```

📄 `app/src/main/java/com/example/climate/service/SelfCheckService.kt`
```kotlin
    /** withContext moves the work to a background thread, then comes back to the main thread. */
    private suspend fun runSelfCheck(startId: Int) = withContext(Dispatchers.Default) {
        for (part in PARTS) {
            delay(STEP_MS) // stands for real work, such as reading a sensor
            ServiceLog.add(NAME, "request $startId: $part OK")
        }
    }
```

- **`scope`** owns all coroutines of this service. `onDestroy()` cancels it. In C++ terms, it is like joining your worker threads in the destructor.
- **`queue`** is a coroutine mutex. It makes requests run one after another without blocking the main thread.

### Why `startId` matters

Several `startService()` calls share **one** service object. Each call gets its own `startId`: 1, 2, 3... One stop is enough to end the service for all of them, so stopping too early loses work.

```mermaid
sequenceDiagram
    participant A as Activity
    participant S as SelfCheckService
    participant OS as Android system

    A->>S: startService, startId = 1
    Note over S: onCreate, once only
    S->>S: request 1 runs
    A->>S: startService, startId = 2
    Note over S: no second onCreate,<br/>request 2 waits in the queue
    S->>OS: stopSelfResult(1)
    OS-->>S: false: a newer request exists
    S->>S: request 2 runs
    S->>OS: stopSelfResult(2)
    OS-->>S: true
    OS->>S: onDestroy()
```

`stopSelfResult(id)` does the same as `stopSelf(id)` and also tells you whether the service will stop.

### What if the system kills the service?

The return value of `onStartCommand()` decides:

| Return value | After a kill | Use for |
|---|---|---|
| `START_NOT_STICKY` | Not recreated, unless requests are pending | Work that can simply be started again. **Used here** |
| `START_STICKY` | Recreated, with a **null** intent | A service that waits for work, such as a media player |
| `START_REDELIVER_INTENT` | Recreated, with the **last** intent again | A job that must finish, such as a file upload |

### The limit you must know

Since Android 8, when the app has been in the background for a few minutes, the system stops its background services. A background app also cannot create new ones. For work that must happen even if the app is closed, use **WorkManager**, not a service.

---

## 5. Foreground service: `PreCoolingService`

Use it for work that the user **started, knows about, and may want to stop**. The price is a notification. The reward is that the service keeps running when the app leaves the screen.

### Sequence: start, run, stop

```mermaid
sequenceDiagram
    actor User
    participant A as ServiceDemoActivity
    participant OS as Android system
    participant S as PreCoolingService
    participant N as Notification
    participant C as SimulatedCabin

    User->>A: tap "Start pre-cooling"
    opt Android 13+ and not allowed yet
        A->>User: ask for notification permission
        User-->>A: allow or deny (the service starts either way)
    end
    A->>OS: startForegroundService(intent)
    Note over OS: 5 second limit starts
    OS->>S: onCreate(): create notification channel
    OS->>S: onStartCommand()
    S->>OS: startForeground(id, notification, type)
    Note over OS: limit met
    OS->>N: show "Now 35°C, target 22°C"
    loop every second until 22°C
        S->>C: coolByOneDegree()
        S->>N: notify(same id): new text
    end
    alt target reached
        S->>OS: stopSelf(latestStartId)
    else user taps "Stop" in the notification
        User->>N: tap Stop
        N->>OS: PendingIntent
        OS->>S: onStartCommand(ACTION_STOP)
        S->>OS: stopSelf(startId)
    else user taps "Stop" on the screen
        User->>A: tap Stop
        A->>OS: stopService(intent)
    end
    OS->>S: onDestroy(): cancel coroutines
    OS->>N: remove
```

### Four things that must all be right

**1. Permissions and type in the manifest.** Since Android 14 every foreground service needs a **type** and the permission for that type.

📄 `app/src/main/AndroidManifest.xml`
```xml
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

📄 `app/src/main/AndroidManifest.xml`
```xml
        <service
            android:name=".service.PreCoolingService"
            android:exported="false"
            android:foregroundServiceType="specialUse">
            <property
                android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
                android:value="Simulated cabin pre-cooling that the user starts and can stop" />
        </service>
```

Other types include `location`, `mediaPlayback` and `dataSync`. None fits cabin cooling, so this uses `specialUse`, which needs an explanation. Google reviews that text if you publish on Google Play. Choose a specific type whenever one fits.

**2. A notification channel**, created before the first notification (`createNotificationChannel()`).

**3. `startForeground()` within five seconds**, on **every** start, before any other work:

📄 `app/src/main/java/com/example/climate/service/PreCoolingService.kt`
```kotlin
        if (intent?.action == ACTION_STOP) {
            stopSelf(startId)
            return START_NOT_STICKY
        }

        // Must happen within five seconds of startForegroundService(), or the system
        // reports the app as failed (ANR). So do it first, on every start.
        enterForeground()

        // A second tap on Start must not create a second cooling loop
        if (coolingJob?.isActive != true) {
            coolingJob = scope.launch { coolDown() }
        }
        return START_NOT_STICKY
```

**4. Start it while the app is visible.** Since Android 12, starting a foreground service from the background throws `ForegroundServiceStartNotAllowedException`, except in a few special cases.

### How the Stop button in the notification works

The notification is drawn by **another process** (System UI), which cannot call your code. You give it a **`PendingIntent`**: an intent plus the right to send it as your app. When the user taps Stop, the system sends it, and `onStartCommand()` receives `ACTION_STOP`.

`FLAG_IMMUTABLE` prevents others from changing the intent.

### Why `stopSelf(id)` and not `stopSelf()`

Suppose the user taps Start again just as the service is finishing. A plain `stopSelf()` would destroy the service while the new start is waiting, and its `startForeground()` would never happen. With the ID, the system ignores the stop because a newer request exists.

---

## 6. Bound service: `CabinSensorService`

Use it when another component needs to **talk to** the service: call functions, read values, receive updates.

### The pieces

```mermaid
classDiagram
    class Service {
        <<Android>>
        +onCreate()
        +onBind(intent) IBinder
        +onUnbind(intent) Boolean
        +onDestroy()
    }
    class ServiceConnection {
        <<Android interface>>
        +onServiceConnected(name, binder)
        +onServiceDisconnected(name)
    }
    class Binder {
        <<Android>>
    }
    class CabinSensorService {
        +temperatureC StateFlow~Int~
        +resetCabin()
    }
    class LocalBinder {
        +getService() CabinSensorService
    }
    class CabinSensorConnection {
        +service StateFlow
        +bind()
        +unbind()
    }
    Service <|-- CabinSensorService
    Binder <|-- LocalBinder
    ServiceConnection <|.. CabinSensorConnection
    CabinSensorService *-- LocalBinder : inner class
    CabinSensorConnection ..> LocalBinder : receives
    CabinSensorConnection --> CabinSensorService : holds while connected
```

### Sequence: bind, use, unbind

```mermaid
sequenceDiagram
    actor User
    participant UI as Screen
    participant C as CabinSensorConnection
    participant OS as Android system
    participant S as CabinSensorService

    User->>UI: tap "Bind"
    UI->>C: bind()
    C->>OS: bindService(intent, connection, BIND_AUTO_CREATE)
    OS-->>C: true (accepted, NOT connected yet)
    OS->>S: onCreate()
    OS->>S: onBind()
    S-->>OS: LocalBinder
    OS->>C: onServiceConnected(binder)
    C->>C: service = binder.getService()
    UI->>S: collect temperatureC
    S-->>UI: 35, 34, 33 ...
    User->>UI: tap "Reset cabin"
    UI->>S: resetCabin(): a plain function call
    User->>UI: tap "Unbind", or leave the screen
    UI->>C: unbind()
    C->>OS: unbindService(connection)
    OS->>S: onUnbind()
    OS->>S: onDestroy()
```

### The service side

📄 `app/src/main/java/com/example/climate/service/CabinSensorService.kt`
```kotlin
    inner class LocalBinder : Binder() {
        fun getService(): CabinSensorService = this@CabinSensorService
    }
```

`inner` means the object keeps a reference to the service that created it. In C++ you would pass `this` to the nested class yourself.

After `getService()`, calls are ordinary function calls: no serialization, no IPC. This works **only** because client and service share a process.

### The client side

📄 `app/src/main/java/com/example/climate/service/CabinSensorConnection.kt`
```kotlin
    fun unbind() {
        if (!isBound) return // calling unbindService() twice throws an exception
        context.unbindService(this)
        isBound = false
        // onServiceDisconnected() is NOT called after a normal unbind, so clear it here
        _service.value = null
        ServiceLog.add(NAME, "unbindService()")
    }
```

📄 `app/src/main/java/com/example/climate/ui/services/ServiceDemoActivity.kt`
```kotlin
    override fun onStop() {
        sensorConnection.unbind()
        super.onStop()
    }
```

- **Binding is asynchronous.** `bindService()` returns before the service exists. Until `onServiceConnected()`, `service` is `null`, and the UI shows "not connected".
- **Unbind in `onStop()`.** Otherwise the Activity leaks its connection. The usual pattern is to bind in `onStart()`. This demo uses a button so you can watch each step.
- A day/night switch also calls `onStop()`, so you must tap Bind again afterwards.

### Local Binder, Messenger or AIDL?

| Client is in | Use | Comparable to |
|---|---|---|
| The same process | **Local Binder** (this example) | Sharing a pointer |
| Another process, simple messages | `Messenger` | A message queue |
| Another process, many functions or parallel calls | **AIDL** | An RPC interface definition |

---

## 7. Lifecycles compared

**Started service** (background and foreground):

```mermaid
stateDiagram-v2
    [*] --> Created: first start, onCreate()
    Created --> Started: onStartCommand(startId = 1)
    Started --> Started: start again, onStartCommand(startId + 1)
    Started --> Foreground: startForeground()
    Foreground --> Foreground: start again
    Started --> Destroyed: stopSelf(), stopService() or system stops it
    Foreground --> Destroyed: stopSelf() or stopService()
    Destroyed --> [*]: onDestroy()
```

**Bound service:**

```mermaid
stateDiagram-v2
    [*] --> Created: first bindService(), onCreate()
    Created --> Bound: onBind()
    Bound --> Bound: more clients bind or unbind, no callback
    Bound --> Unbound: last client unbinds, onUnbind()
    Unbound --> [*]: onDestroy()
```

- `onBind()` runs **once**. Later clients get the same `IBinder` from the system.
- A service can be **both** started and bound. Then it ends only when it has been stopped **and** all clients have unbound. A music player works like this: started so that it keeps playing, bound so that the screen can control it.

---

## 8. Which one should I use?

```mermaid
flowchart TD
    Q0{"Only needed while<br/>the screen is open?"}
    Q1{"Does another component<br/>call its functions?"}
    Q2{"Must it survive the app<br/>being closed, or run later?"}
    Q3{"Should it continue now,<br/>and does the user know about it?"}
    VM["No service:<br/>coroutine in a ViewModel"]
    BD["Bound service"]
    WM["WorkManager"]
    FG["Foreground service"]
    BG["Background service<br/>(short job, app visible)"]

    Q1 -- yes --> BD
    Q1 -- no --> Q0
    Q0 -- yes --> VM
    Q0 -- no --> Q2
    Q2 -- yes --> WM
    Q2 -- no --> Q3
    Q3 -- yes --> FG
    Q3 -- no --> BG
```

In modern apps the plain background service is **rarely** the best answer. Learn it, because the other two build on the same lifecycle.

---

## 9. Services in a car

- **Parked and driving.** This app is not marked `distractionOptimized`, so AAOS covers its **screens** while driving. A service has no screen, so a running foreground service is a separate matter: decide on purpose what it may do while the car moves.
- **Users.** AAOS runs a system user (User 0) and driver users (User 10 and up). A service runs for the user whose app started it. See [`07-cai-len-aaos.md`](07-cai-len-aaos.md).
- **You will meet bound services everywhere.** `CarPropertyManager`, the usual door to vehicle data, talks to the system's car service through Binder, in another process. The ideas in section 6 (connect, wait, may disconnect) apply there too.

---

## 10. Tests

| Test | Runs on | Checks |
|---|---|---|
| `test/.../service/SimulatedCabinTest.kt` | JVM | The cabin cools by one degree and never goes below the target |
| `androidTest/.../ServicesTest.kt` | Device | The real lifecycle of all three services |

```bash
./gradlew testDebugUnitTest
```

```bash
ANDROID_SERIAL=<serial> ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.climate.ServicesTest
```

**What has been checked so far**
- The app, tests and lint build without errors, and the unit tests pass.
- The service classes were run on the JVM with Robolectric in a separate copy of the project: two requests in a queue, cancellation halfway, cooling down to 22°C, notification text and type, stop action, bind, reset, unbind, and leaving the screen.
- **Not run yet:** `ServicesTest` and the Service Lab on a car or emulator, because none was available. Robolectric imitates Android. It does not enforce the five-second limit, permissions, background limits or real `startId` handling, so check those on a device.

---

## 11. Common mistakes

| Mistake | Result | Do this |
|---|---|---|
| Slow work directly in `onStartCommand()` | UI freezes, then ANR | Launch a coroutine on another dispatcher |
| Forgetting `stopSelf()` | The service runs for nothing | Stop when the work is done |
| `stopSelf()` with several requests | Waiting requests are lost | `stopSelf(startId)` |
| Not cancelling coroutines in `onDestroy()` | Work continues after the service is gone | `scope.cancel()` |
| Late or missing `startForeground()` | The system reports an ANR | Call it first in `onStartCommand()` |
| No foreground type permission (Android 14+) | `SecurityException` | Declare type **and** permission |
| Type in code differs from the manifest | `IllegalArgumentException` | Keep both the same |
| Using the service right after `bindService()` | It is still `null` | Wait for `onServiceConnected()` |
| Waiting for `onServiceDisconnected()` after `unbindService()` | It never comes | Clear your reference yourself |
| No `unbindService()` | Leaked connection, service stays alive | Unbind in `onStop()` |
| `exported="true"` without need | Other apps can start your service | `exported="false"` |

---

## 12. Exercises

1. **Easy:** add a fourth part, `"sensor"`, to the self-check. How long does it take now?
2. **Easy:** replace `stopSelfResult(startId)` with `stopSelf()` and tap Start twice. Which request is lost? Explain why, then undo it.
3. **Medium:** bind in `onStart()` instead of with the button. What happens in the log during a day/night switch?
4. **Medium:** let pre-cooling use the temperature chosen on the climate screen as its target. Hint: both need one shared `ClimateRepository` that exposes a `StateFlow` ([`08-mo-rong.md`](08-mo-rong.md), section 1).
5. **Hard:** make `PreCoolingService` both started and bound, so the screen can show "running" or "stopped". When is `onDestroy()` called now?

---

## References

- [Services overview](https://developer.android.com/develop/background-work/services)
- [Bound services](https://developer.android.com/develop/background-work/services/bound-services)
- [Launch a foreground service](https://developer.android.com/develop/background-work/services/fgs/launch)
- [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [Starting foreground services from the background](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- [Background execution limits](https://developer.android.com/about/versions/oreo/background)
