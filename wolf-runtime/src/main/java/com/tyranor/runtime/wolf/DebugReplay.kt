package com.tyranor.runtime.wolf

import android.util.Log
import org.json.JSONObject

/** Each step drives the ordinary host input path. Only the clock is virtual. */
class DebugReplay(script: String, private val live: Boolean = false) {
    data class Step(val milliseconds: Long, val key: Int = -1, val text: String? = null, val heldMask: Int = -1,
                    val pointer: PointerSample? = null)
    /** -1 keeps saves in memory. Plain persist uses the original profile 0. */
    var saveProfile = -1
        private set
    private val commands = buildList<Pair<Int, List<String>>> {
        val whitespace = Regex("\\s+")
        script.lineSequence().forEachIndexed { index, raw ->
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) return@forEachIndexed
            val args = line.split(whitespace)
            if (args.first() == "persist") {
                // Only a replay can opt into its own per-game disk directory.
                require(!live && saveProfile < 0 && args.size in 1..2 && isEmpty())
                saveProfile = args.getOrNull(1)?.toInt()?.also { require(it in 1..9999) } ?: 0
            } else if (args.first() == "keys") {
                // Press immediately, then let the normal wait path advance
                // the clock after every key, including the last one.
                require(args.size == 3 && args[1].toInt() in 1..216000)
                val keys = args[2]
                require(size + keys.length + 1 <= 16384 && keys.all { it in "UDLRZXS" })
                keys.forEachIndexed { i, key ->
                    add(index + 1 to listOf("wait", if (i == 0) "0" else args[1], key.toString()))
                }
                add(index + 1 to listOf("wait", args[1]))
            } else {
                add(index + 1 to args)
            }
        }
    }
    private var pc = 0
    private var started = live
    private var frame = 0
    private var deadline = -1
    private var target = -1
    private var titleWait = 0
    private var returnedToTitle = false
    private val allowed = mutableSetOf<String>()
    private var inputs = 0
    private var lastConfirm = -30
    private var savedFrame = -1
    private var simulatedFrames = 0
    val position get() = "line=${commands.getOrNull(pc)?.first ?: 0} frame=$frame"

    init {
        require(commands.isNotEmpty() && commands.size <= 16384)
        // Memory snapshots cannot roll back files already written to disk.
        require(saveProfile < 0 || commands.none { it.second.first() == "save" || it.second.first() == "load" })
    }

    private fun tick(frames: Int): Step {
        require(frames in 1..30 && simulatedFrames + frames <= 216000)
        simulatedFrames += frames
        val before = frame
        frame += frames
        return Step(((frame*1000L+59)/60) - ((before*1000L+59)/60))
    }

    private fun record(command: String) {
        if (!live) Log.i("WolfTAS", "STEP $command")
    }

    private fun input(key: Int, name: String): Step {
        inputs++
        record("at $frame $name")
        return Step(0, key)
    }

    private var lastMissingTiles: String? = null

    fun next(
        state: JSONObject,
        readCell: (Int, Int, Int) -> Int,
        readGlobal: (Int) -> Int,
        readActor: (Int) -> IntArray
    ): Step? {
        val missing = state.optJSONArray("missingTiles")?.let { "map=${state.optInt("mapId")} ids=$it" }
        if (missing != null && missing != lastMissingTiles)
            Log.w("WolfTAS","MISSING_TILES frame=$frame $missing")
        lastMissingTiles = missing
        if (state.optBoolean("returnedToTitle")) {
            returnedToTitle = true
            savedFrame = -1
            Log.i("WolfTAS","RETURN_TITLE frame=$frame")
        }
        check(!state.optBoolean("quit") && state.optInt("unsupported") == 0) {
            "event=${state.optInt("event")} issue=${state.optJSONArray("issue")}"
        }
        while (pc < commands.size && commands[pc].second.first() == "allow") {
            val fields = commands[pc++].second
            require(fields.size == 4)
            allowed.add(fields.drop(1).joinToString(" "))
            record(fields.joinToString(" "))
        }
        if (!live) state.optJSONArray("parallelIssues")?.let { issues ->
            for (i in 0 until issues.length()) {
                val item = issues.getJSONArray(i)
                val id = (0..2).joinToString(" ") { item.getInt(it).toString() }
                check(id in allowed) { "parallel=$item" }
            }
        }
        while (pc < commands.size) {
            val args = commands[pc].second
            val op = args.first()
            val options = state.optJSONArray("options")?.length() ?: 0
            // Command 230 permits movement during a running cutscene.
            val walk = state.optBoolean("canWalk") && !state.optBoolean("walking") &&
                !state.optBoolean("talking")
            if (!started) {
                require(op == "title" && args.size == 2)
                if (options == 0) {
                    if (state.has("textInput") || walk) {
                        started = true
                        pc++
                        continue
                    }
                    check(++titleWait <= 1200) { "Title timeout" }
                    val confirmSplash = state.optBoolean("keyWait") || state.optString("message").isNotEmpty()
                    return Step(500, if (confirmSplash) 5 else -1)
                }
                val index = args[1].toInt()
                require(index in 0 until options)
                started = true
                pc++
                if (saveProfile >= 0) record(if (saveProfile == 0) "persist" else "persist $saveProfile")
                record("title $index")
                return Step(0,100+index)
            }
            when (op) {
                "returned" -> {
                    require(args.size == 3)
                    val selected = state.optInt("selection", -1)
                    check(returnedToTitle && state.has("startupMap") && !state.has("mapId") &&
                        options > 0 && args[1].toInt() == options && args[2].toInt() == selected) {
                        "Expected title after return, options=$options selection=$selected"
                    }
                    returnedToTitle = false
                    Log.i("WolfTAS", "TITLE frame=$frame options=$options selection=$selected")
                    record(args.joinToString(" "))
                    pc++
                }
                "save", "load" -> {
                    require(!live && args.size == 1 && state.has("map"))
                    val previous = frame
                    if (op == "save") savedFrame = frame else {
                        check(savedFrame >= 0) { "Missing checkpoint" }
                        frame = savedFrame
                        lastConfirm = -30
                    }
                    pc++
                    record(op)
                    Log.i("WolfTAS", "SLOT $op from=$previous frame=$frame")
                    val delta = (frame*1000L+59)/60 - (previous*1000L+59)/60
                    return Step(delta, if (op == "save") -3 else -4)
                }
                "icons" -> {
                    require(!live && args.size >= 3)
                    val ids = state.optJSONObject("captionIcons")?.optJSONArray(args[1])
                    val actual = List(ids?.length() ?: 0) { ids!!.getInt(it) }
                    check(actual == args.drop(2).map(String::toInt)) { "expected=$args actual=$actual" }
                    Log.i("WolfTAS", "ICONS frame=$frame layer=${args[1]} icons=$actual")
                    record(args.joinToString(" "))
                    pc++
                }
                "event" -> {
                    require(!live && args.size == 2)
                    val id = state.optInt("event", -1)
                    check(state.optBoolean("talking") && id == args[1].toInt()) {
                        "Expected active event=${args[1]}, event=$id talking=${state.optBoolean("talking")}"
                    }
                    Log.i("WolfTAS", "EVENT frame=$frame map=${state.optInt("mapId")} event=$id")
                    record(args.joinToString(" "))
                    pc++
                }
                "auto", "auto-text" -> {
                    val textTarget = op == "auto-text"
                    if (textTarget) require(!live && args.size >= 4)
                    else require(args.size == 2 || !live && args.size == 3)
                    val limit = args[1].toInt()
                    require(limit in 1..216000)
                    val targetMap = if (textTarget) null else args.getOrNull(2)?.toInt()
                    require(targetMap == null || targetMap >= 0)
                    val map = state.optInt("mapId", -1)
                    val layer = if (textTarget) args[2].toInt().toString() else null
                    val matched = layer != null &&
                        state.optJSONObject("captions")?.optString(layer) == args.drop(3).joinToString(" ")
                    if (map == targetMap || matched || walk || options > 0 || state.has("textInput") ||
                        state.optBoolean("keyWait") && !state.optBoolean("confirmReady")) {
                        check(targetMap == null || map == targetMap) {
                            "Expected map=$targetMap before input, actual=$map"
                        }
                        check(!textTarget || matched) { "Expected text on layer=$layer before input" }
                        record("at $frame")
                        if (targetMap != null) {
                            Log.i("WolfTAS", "MAP frame=$frame map=$map event=${state.optInt("event")}")
                            record("auto 1 $map")
                        } else if (matched) {
                            Log.i("WolfTAS", "TEXT frame=$frame map=$map layer=$layer ${args.drop(3).joinToString(" ")}")
                            record("auto-text 1 " + args.drop(2).joinToString(" "))
                        }
                        deadline = -1
                        pc++
                        continue
                    }
                    if (deadline < 0) deadline = frame + limit
                    check(frame < deadline) { "Auto timeout" }
                    if (state.optBoolean("confirmReady") && frame-lastConfirm >= 30) {
                        lastConfirm = frame
                        return input(5,"confirm")
                    }
                    return tick(minOf(30,deadline-frame))
                }
                "text" -> {
                    require(args.size >= 2)
                    check(state.has("textInput")) { "Expected text input" }
                    val value = args.drop(1).joinToString(" ")
                    Log.i("WolfTAS", "TEXT_INPUT frame=$frame value=$value")
                    record(args.joinToString(" "))
                    pc++
                    return Step(0, text = value)
                }
                "mouse" -> {
                    require(args.size == 4)
                    val point = PointerSample(args[1].toInt(), args[2].toInt(), args[3].toInt())
                    record(args.joinToString(" "))
                    pc++
                    return Step(0, pointer = point)
                }
                "hold" -> {
                    require(args.size == 2)
                    val spec = args[1]
                    var mask = 0
                    if (spec != "-" && spec != "none") {
                        require(spec.isNotEmpty() && spec.all { it in "UDLRZXS" })
                        for (c in spec) {
                            val wolf = when (c) {
                                'U' -> 8
                                'D' -> 2
                                'L' -> 4
                                'R' -> 6
                                'Z' -> 10
                                'X' -> 11
                                'S' -> 12
                                else -> 0
                            }
                            if (wolf > 0) mask = mask or (1 shl wolf)
                        }
                    }
                    record(args.joinToString(" "))
                    pc++
                    return Step(0, heldMask = mask)
                }
                "at", "wait" -> {
                    require(args.size in 2..3)
                    if (target < 0) {
                        val n = args[1].toInt()
                        require(n in 0..216000)
                        target = if (op == "wait") frame+n else n
                    }
                    require(target >= frame)
                    if (frame < target) return tick(minOf(30,target-frame))
                    target = -1
                    pc++
                    if (args.size == 2) {
                        record("at $frame")
                        continue
                    }
                    val key = when (args[2]) {
                        "confirm" -> {
                            check(state.optBoolean("confirmReady") && options == 0) { "Expected confirmation" }
                            5
                        }
                        "Z" -> 5
                        "X" -> 0
                        "S" -> 12
                        "U" -> 8
                        "D" -> 2
                        "L" -> 4
                        "R" -> 6
                        "DL", "LD" -> 1
                        "DR", "RD" -> 3
                        "UL", "LU" -> 7
                        "UR", "RU" -> 9
                        else -> error("Unknown input")
                    }
                    return input(key,args[2])
                }
                "erased" -> {
                    val events = state.getJSONArray("erasedEvents")
                    val actual = (0 until events.length()).map { events.getInt(it) }.sorted()
                    val expected = args.drop(1).map { it.toInt() }.sorted()
                    check(actual == expected) { "expected=$expected erased=$actual" }
                    Log.i("WolfTAS","ERASED frame=$frame events=$actual")
                    record(args.joinToString(" "))
                    pc++
                }
                "actor" -> {
                    require(!live && (args.size == 2 || args.size == 5))
                    val event = args[1].toInt()
                    val pose = readActor(event).toList()
                    if (args.size == 5) {
                        check(pose == args.drop(2).map(String::toInt)) { "expected=$args actual=$pose" }
                    }
                    Log.i("WolfTAS","ACTOR frame=$frame event=$event halfX,halfY,direction=$pose")
                    record("actor $event " + pose.joinToString(" "))
                    pc++
                }
                "var" -> {
                    require(!live && args.size == 3)
                    val index = args[1].toInt()
                    val actual = readGlobal(index)
                    check(actual == args[2].toInt()) { "expected=$args actual=$actual" }
                    Log.i("WolfTAS","VAR frame=$frame [$index]=$actual")
                    record(args.joinToString(" "))
                    pc++
                }
                "cdb" -> {
                    require(!live && args.size == 5)
                    val (table, row, field, expected) = args.drop(1).map(String::toInt)
                    val actual = readCell(table, row, field)
                    check(actual == expected) { "expected=$args actual=$actual" }
                    Log.i("WolfTAS","CDB frame=$frame [$table,$row,$field]=$actual")
                    record(args.joinToString(" "))
                    pc++
                }
                "gold" -> {
                    require(args.size == 2)
                    val actual = state.getInt("gold")
                    check(actual == args[1].toInt()) { "expected=$args gold=$actual" }
                    Log.i("WolfTAS","GOLD frame=$frame amount=$actual")
                    record(args.joinToString(" "))
                    pc++
                }
                "saves" -> {
                    require(args.size == 3)
                    val saved = state.getInt("saved")
                    val loaded = state.getInt("loaded")
                    check(args[1].toInt() == saved && args[2].toInt() == loaded) {
                        "expected=$args saved=$saved loaded=$loaded"
                    }
                    Log.i("WolfTAS","SAVES frame=$frame saved=$saved loaded=$loaded")
                    record(args.joinToString(" "))
                    pc++
                }
                "camera" -> {
                    require(args.size == 3)
                    val view = state.getJSONArray("camera")
                    check(args[1].toInt() == view.getInt(0) && args[2].toInt() == view.getInt(1)) {
                        "expected=$args actual=$view"
                    }
                    Log.i("WolfTAS","CAMERA frame=$frame origin=$view")
                    record(args.joinToString(" "))
                    pc++
                }
                "check" -> {
                    require(args.size >= 5)
                    val mode = when {
                        options > 0 -> "menu"
                        state.optBoolean("keyWait") -> "key"
                        state.optString("message").isNotEmpty() -> "message"
                        walk -> "walk"
                        else -> "busy"
                    }
                    val actual = listOf("check", state.optInt("mapId",-1).toString(),
                        state.optInt("x",-1).toString(),state.optInt("y",-1).toString(),mode)
                    val layers = state.optJSONArray("layers")
                    val ids = (0 until (layers?.length() ?: 0)).map { layers!!.getInt(it) }
                    val matches = args.drop(5).all { token ->
                        val absent = token.startsWith('!')
                        val id = token.removePrefix("!").toInt()
                        (id in ids) != absent
                    }
                    check(args.take(5) == actual && matches) {
                        "expected=$args actual=$actual layers=$ids"
                    }
                    Log.i("WolfTAS","CHECK frame=$frame ${actual.drop(1)} layers=$ids")
                    record(args.joinToString(" "))
                    pc++
                }
                else -> error("Unknown operation $op")
            }
        }
        check(started)
        Log.i("WolfTAS","PASS frame=$frame inputs=$inputs")
        return null
    }
}
