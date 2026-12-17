package com.worck.app

import android.content.Context
import java.time.LocalDateTime

/** Greeting and quote for each opening of the app. */
object Lines {
    private fun prefs(context: Context) = context.getSharedPreferences("lines", Context.MODE_PRIVATE)

    /** A line that has never been shown on this phone, or null once all are used. */
    fun quote(context: Context): String? {
        val prefs = prefs(context)
        val seen = prefs.getStringSet("quotes", emptySet()).orEmpty()
        val pick = written.filter { it !in seen && Mood.fits(it, context) }.randomOrNull() ?: mixed().filter { it !in seen && Mood.fits(it, context) }.randomOrNull() ?: return null
        prefs.edit().putStringSet("quotes", seen + pick).apply()
        return pick
    }

    fun mixed() = mixes.flatMap { (situations, reactions) -> situations.flatMap { a -> reactions.map { b -> "$a, $b" } } }

    /** Each greeting for the time of day is used once before any comes back. */
    fun greeting(context: Context, now: LocalDateTime = LocalDateTime.now()): String {
        val pool = anytime + when (now.hour) {
            in 5..11 -> morning
            in 12..15 -> afternoon
            in 16..20 -> evening
            else -> night
        }
        val prefs = prefs(context)
        val last = prefs.getString("lastGreeting", null)
        var seen = prefs.getStringSet("greetings", emptySet()).orEmpty()
        if (pool.all { it in seen }) seen = seen - pool.toSet()
        val pick = pool.filter { it !in seen && it != last }.randomOrNull() ?: pool.random()
        prefs.edit().putStringSet("greetings", seen + pick).putString("lastGreeting", pick).apply()
        return pick
    }

    private val morning = listOf(
        "Kaalai vanakkam", "Ezhundhutiya da?", "Kaapi aacha?", "Vidinjiduchu thala", "Idli saaptiya?", "Kulichiya illaya?", "Suprabhatham bro",
        "Sooriyan vandhaachu", "Pallu thechiya?", "Pudhu naal machi", "Pongal ready-a?", "Thookam pocha?", "Aarambikalama?", "Kan thorandhucha?",
        "Sudu kaapi podu", "Innaiku namma naal", "Seekirame vandhuta", "Dosai wait pannudhu"
    )
    private val afternoon = listOf(
        "Madhiya vanakkam", "Saaptiya machi?", "Sothu ready-a?", "Veyil kolludhu pa", "Sambar saadham time", "Thoongidadha da", "Mor kudi bro",
        "Biriyani unda?", "Meals mudinjudha?", "Kutti thookama?", "Paadhi naal over", "Fan-a podu da", "Thayir saadham vibe", "Appalam irukka?",
        "Saapadu mukkiyam", "Kan sokkudha?"
    )
    private val evening = listOf(
        "Maalai vanakkam", "Tea sollu machi", "Bajji saapdalama?", "Innum velai-ah?", "Veetuku polama?", "Tea kadai time", "Vada sooda iruku",
        "Mudichitiya thala?", "Sayangalam vibe", "Bonda venuma?", "Beach polama?", "Naal semma-va?", "Sundal time machi", "Kalakita innaiku",
        "Traffic paathu po", "Samosa irukku da"
    )
    private val night = listOf(
        "Iravu vanakkam", "Thoongaliya da?", "Innum muzhippa?", "Aandhai-ya nee?", "Parotta time machi", "Pei varum neram", "Poi thoongu da",
        "Nila-vum online", "Kan eriyudha?", "Night shift-ah?", "Maggi podalama?", "Oore thoongudhu", "Laptop-a moodu da", "Kanavu kaanu po",
        "Naalaiku paakalam", "Saamathula edit-ah?"
    )
    private val anytime = listOf(
        "Vanakkam machi", "Vaanga thala", "Enna vishesham?", "Vandhutiya raasa", "Eppadi irukka?", "Vaa da singam", "Mass entry bro",
        "Sollunga boss", "Vandhutaan ayya", "Semma timing", "Vaa vaathiyare", "Nalama machi?", "Enna da nilavaram", "Gethu-a vandhuta",
        "Thala vandhaachu", "Vanga ukkarunga", "Enna plan thala?", "Kalakalaama?", "Ready-a machi?", "Editor ayya varga"
    )

    val written = listOf(
        "Ctrl+Z fixes edits, not exes 💔", "Final_v27 is a personality trait 📁", "Rendering is an editor's paid leave 🏖️",
        "Cut the clip, not your dreams ✂️", "Editors blink at 24fps 👀", "Talent is temporary, autosave is God 🙏",
        "Great edits begin with a crashed app 💥", "Keyframes move. So should you 🏃", "Trust the process, not the preview 🎞️",
        "Nobody claps for audio sync. Sync anyway 🎧", "Be the b-roll that saves the story 🎬", "Jump cut straight to the success part ⏭️",
        "One more export and I touch grass 🌱", "Media offline. Editor also offline 📴", "Messy timeline, masterpiece loading 🧩",
        "Good cut, bad back, strong chai ☕", "Deadlines fear editors with headphones 🎧", "Proxy files, original hustle 🔥",
        "Motion blur hides mistakes. Move fast 💨", "Edit like the client has taste 🤌", "Ripple delete the negativity 🗑️",
        "Nest your problems and rename them 📦", "The cut is invisible, so is my salary 🫥", "An editor's love language is clean bins 🗂️",
        "Low bitrate body, high bitrate edits 💭", "We'll fix it in post. Post is tired 😮‍💨", "Every J-cut starts with a leap of faith 🪂",
        "Behind every reel is an unpaid sound search 🔊", "Warp Stabilizer can't fix my hands or life 🫨", "My LUTs have LUTs 🎨",
        "The hook is 3 seconds. The pain is 3 days 🪝", "Kerning is cheaper than therapy 🔤", "Designers don't age, they get revised 📝",
        "White space is not empty, it's expensive ⬜", "Align yourself before you align the logo 📐", "Comic Sans heard you talking 👂",
        "Make the logo bigger, make the ego smaller 🔍", "A designer's diet: coffee and hex codes ☕", "I see dead pixels 👻",
        "Life has no grid. Use guides 📏", "Good design is invisible. So is the budget 🫥", "My type? Sans serif, bold, on time 🅰️",
        "Layer 47 copy copy final is my legacy 🧅", "Pen tool skills, crayon salary 🖍️", "Contrast is everything. So is lunch 🍛",
        "#000000 is my happy colour 🖤", "Crop the drama, keep the subject 🖼️", "Designers judge menus before the food 📋",
        "Gradient outside, flat inside 🌈", "Stock photo smile, RAW file pain 🙂", "RGB dreams, CMYK reality 🖨️", "Opacity 100%, energy 12% 🔋",
        "Snap to grid, snap out of laziness 🧲", "Pixel perfect work, 144p sleep 😴", "Rasterise the doubt, vector the dream ✨",
        "I put the dead in deadline ☠️", "My will just says: clear my cache 🪦", "Dead inside, live on the timeline 🧟",
        "Editors see the light. It's a monitor 🖥️", "Skeletons have better posture than editors 🦴", "Grim Reaper came. I sent him v2 💀",
        "Haunted by a font I used in 2019 👻", "Hell is a shared drive with no folders 🔥", "We all end in credits. Edit well 🎬",
        "Zombies skip editors. No brains left 🧠", "Bury me with my project files ⚰️", "My plants died. The project lives 🥀",
        "Death, taxes and 'one last change' 📝", "Here lies an editor. Cause: feedback 🪦", "Ghosts are just designers on 20% opacity 👻",
        "I killed my darlings. The client wants them 🔪", "RIP to the layer I forgot to rename 🕯️", "Funeral theme: black, centred, no drop shadow ⚫",
        "My spine is now a Bezier curve 🦴", "Corrupt file, pure heart, no backup 💔", "The afterlife better have After Effects 😇",
        "Autosave failed. Arrange the flowers 💐", "Every render bar is a countdown to death ⏳", "Cut, bleed, trim. Print is violent 🩸",
        "Client sonna 'chinna change' periya poi 🤥", "Kashtapattu edit pannu, gethu-a export pannu 😎", "Oru tea podhum, ulagathaye edit pannuven ☕",
        "Render aagudhu, naan saapida poren 🍛", "Idli soft, edit deadline hard 🍚", "Vaazhkai oru timeline, gap vidadha 🎞️",
        "Sothula uppu illa, edit la cut illa 🧂", "Dei, phone-a vechitu timeline thora 📱", "Parotta maari layers, salna maari grade 🫓",
        "Nalla editor-ku sothu late-a dhaan 🍽️", "Veyil 40 degree, editing PC 90 degree 🥵", "Mokka footage-um mass-a maathuvom 🔥",
        "Edit mudicha biriyani, mudikala na feedback 🍗", "Timeline perusu, RAM dhaan chinnadhu 🧠", "Sondhakaaran: innum video dhaan edit-ah? 🙄",
        "Auto meter maari dhaan edit budget 🛺", "Power cut dhaan editor-ku leave ⚡", "Thala vali illa, client feedback dhaan 🤕",
        "Mudiyadhu nu solladha, render nu sollu 😏", "Kovam vandha cut pannu, clip-a mattum ✂️", "Logo-va perusakku, sambalam chinnadhu 🔍",
        "Font maathina life maaruma? Maarum 🔤", "Designer kanna paaru, hex code theriyum 👁️", "Poster design free-ah? Naan enna trust-ah? 🙏",
        "Dosa maari flip pannadha, adhu logo 🥞", "Keyframe podu machan, kavalai vidu 🎯", "Export pannitu thoongu, illana thoongadha 😵",
        "Reel 30 second, edit 30 mani neram ⏱️", "I'm on a seafood diet. I see footage, I edit 🍤", "Why did the clip cry? It got trimmed 😢",
        "My cursor needs a break. It has a point 🖱️", "The keyboard has shifts. Editors have three ⌨️", "A snail just overtook my upload 🐌",
        "Why are designers calm? They have layers 🧅", "My transitions are smooth. I am not 🕺", "Fonts walk into a bar. 'Not your type' 🍻",
        "I mask well. Ask my rotoscope 🎭", "The colour wheel and I go in circles 🎡", "I'd tell a frame rate joke, but it drops 📉",
        "My mouse has seen things 🐭", "Brain has 47 sequences open 🎵", "I lift. Mostly shadows and blacks 🏋️", "King, the crown is on layer 1 👑",
        "Cry, wipe the lens, grade, dominate 💧", "Be a lion. But a lion who labels layers 🦁", "Edit in silence, let the reel scream 😤",
        "Stand tall, editor. Fix that posture 🪑", "Fall seven times, blame the codec 🎥", "Discipline beats motivation and presets 🥊",
        "Real editors back up in two places 💽", "Strong editors ask for help and references 🤝", "You survived 100% of client calls so far 🏆",
        "Legends are tired editors who stayed 🗿", "Get rich or die exporting 💰", "Your worst cut beats their no cut ✂️",
        "Today's rough cut is tomorrow's showreel 🎬", "Design like nobody will say 'make it pop' 💥", "Warriors rest during renders only ⚔️"
    )

    private val mixes = listOf(
        listOf(
            "Render failed at 99%", "Client wants v14", "The scratch disk is full", "Export is due in an hour", "Footage came vertical",
            "Audio is pure wind", "Brief is one emoji", "Premiere crashed again", "Edit budget is 'exposure'", "Client ghosted after v9",
            "Music got copyrighted", "Feedback came at 2 AM", "WiFi died mid-upload", "Export came out green", "Shoot had no focus",
            "Project file is corrupt", "They want the reel viral", "Edit laptop is now a stove", "Edit invoice still unpaid",
            "Client's cousin also edits", "Subtitle has one typo", "Timeline has 90 layers", "Autosave was off", "Captions lost their sync",
            "Reel needs a new hook"
        ) to listOf(
            "still undefeated 💪", "I choose peace ☮️", "send biriyani 🍗", "tell my mom I tried 🫡", "we ride at dawn 🐎", "character development 📈",
            "my villain arc begins 🦹", "this is fine 🔥", "I laugh in ProRes 😂", "bring the holy water 💦", "coffee will handle it ☕",
            "my ancestors are watching 👻", "plot twist: I win 🏆", "I have seen worse 😎", "therapy is cheaper 🛋️", "nothing a nap can't fix 😴",
            "dig the grave wider ⚰️", "the show goes on 🎪", "God is testing his editor 🙏", "time to act busy 🕶️", "heart rate in 60fps 💓",
            "I was born for this 🦁", "crying in 4K 😭", "pressure makes diamonds 💎", "smile and keyframe 🙂", "deep breath, then Ctrl+S 💾"
        ),
        listOf(
            "Client feedback vandhuchu", "Render nikkudhu", "Edit pannumbodhu current cut", "Edit payment innum varala", "Edit deadline innaiku",
            "Premiere hang aagiduchu", "Timeline-ae theriyala", "Hard disk full-u", "Upload slow-a irukku", "Change mela change",
            "Footage mokka-a irukku", "Oru edit rendu aachu", "Export green-a varudhu", "Logo innum perusa venuma", "Font pidikala-nu sonnaanga",
            "Audio-la kaathu satham", "Version 12 ready", "Thumbnail set aagala", "Colour grade sodhapiduchu", "Reel reach aagala",
            "Project file kaanom", "Poster-la spelling mistake"
        ) to listOf(
            "paravala paathukalam 😎", "naan singam da 🦁", "oru tea sollu ☕", "vidu machan 🤷", "kadavul irukaar 🙏", "mudichitu dhaan thookam 💪",
            "biriyani dhaan theervu 🍗", "sirichikitte azhuven 😂", "ellam nanmaikke 🪔", "idhuvum kadandhu pogum 🌊", "naan velila illa 🫥",
            "thala suthudhu 😵", "gethu koraiyadhu 🕶️", "amma kitta solliduven 😭", "konjam thoongikkaren 😴", "adutha scene mass 🔥",
            "veetuku poren bye 👋", "manasu thangam da 🥇", "odu odu odu 🏃", "saavu bayam illa ⚰️", "namma mudippom ✅", "vaa paathukalam 🥊",
            "idhu verum trailer 🎬"
        ),
        listOf(
            "Logo must be bigger", "Client hates white space", "Font is missing again", "They said 'make it pop'", "Kerning looks drunk",
            "Print came out purple", "Logo arrived as a JPEG", "Artboard 64 is final", "Brand colour is 'bluish'", "Client designed it in Word",
            "Photoshop ate my RAM", "Mockup beat the product", "Layers are unnamed", "Poster has 900 words", "Pen tool betrayed me",
            "Moodboard is just vibes", "Grid is off by 1px", "They chose option C", "Illustrator froze again", "Carousel is now 14 slides"
        ) to listOf(
            "king still standing 👑", "stone face activated 🗿", "the comeback is personal 🥊", "lions don't explain 🦁", "we design anyway 🧱",
            "art has no mercy 😤", "invoice the universe 🧾", "soldier on, with snacks 🍟", "no tears, only vectors 💦", "main character energy 🎬",
            "legend in progress ⏳", "wolves skip drama 🐺", "today we conquer ⚔️", "light a candle 🕯️", "I felt my soul leave 👻",
            "Picasso also suffered 🎨", "my eye is twitching 👁️", "call the font police 🚓", "breathe in, export out 😮‍💨", "bury it with honour ⚰️"
        )
    )
}

/** The facts go in the title. These follow in the body, and may repeat over time. */
object AlertLines {
    val event = listOf(
        "Charge the batteries. Yours too 🔋", "Write your will, then your shot list 📝", "Run now or forever hold your tripod ☠️",
        "Ready-a? Illa odi poiduviya? 🏃", "Memory card empty-a? Conscience clear-a? 💀", "The calendar remembers. So do ghosts 👻",
        "Confirm pannu, illana saabam viduven 🔮"
    )
    val morning = listOf(
        "Nobody survives, but we export ⚰️", "Wake the timeline. Let the dead clips rise 🧟", "Your chair has missed your suffering 🪑",
        "Uyir irukku la? Appo edit pannu 💀", "Feed the render gods before they feed on you 🔥", "Today's forecast: cuts, blood, one more revision 🩸",
        "Ezhundhiru. Timeline un saavukku wait pannudhu ⚰️", "Die trying, but save the project first 💾"
    )
    val emptyMorning = listOf(
        "Suspiciously peaceful. Like a horror intro 👻", "An empty timeline is a shallow grave. Fill it ⚰️",
        "Velai illa na nimmadhi illa, client varuvaan 💀", "Plan something before a client plans it for you 🔪",
        "Quiet. Too quiet. Someone is typing 'small change' 🩸"
    )
    val blockReminder = listOf(
        "Say goodbye to your loved ones 🕯️", "Last meal, last sip, then we cut 🔪", "The timeline is hungry. You are the snack 🧟",
        "Kadaisi tea kudichuko, aprom uyir pogum ☕", "Walk towards the light. It's the monitor 🖥️", "Any last words? Type them in the notes ⚰️",
        "Saavu kooda late-a varum, deadline varaadhu ☠️"
    )
    val blockFinished = listOf(
        "Or did it finish you? 💀", "Time of death: now. Confirm the body 🪦", "Is it exported or just buried? ⚰️",
        "Mudinjudha, illa unna mudichudha? ☠️", "Blink twice if you need 30 more minutes 👁️", "Pull the plug or keep it on life support? 🏥",
        "Clip sethucha, nee sethucha? 🧟"
    )
    val nothingLogged = listOf(
        "Should we inform the family? 🪦", "Are you resting, or resting in peace? ⚰️", "Police will ask about this gap in the timeline 🔎",
        "Uyiroda irukiya? Oru log podu 💀", "Your timeline flatlined. Log something 📉", "Innaiku velai paathiya, illa aavi-ya suthuniya? 👻",
        "No log, no alibi 🔪"
    )
    val overtime = listOf(
        "Even the Grim Reaper clocked out ☠️", "Export yourself home before they export your body ⚰️",
        "Overtime pays in back pain and early funerals 🪦", "Podhum da. Chair-ke moochu mutudhu 💀", "Your spine filed a missing person report 🦴",
        "Veetuku po, illana photo-ku maalai poduvanga 🌼", "The vampire shift starts now. You're not one 🧛"
    )
    val deadline = listOf(
        "Choose your coffin colour ⚰️", "It's called a deadline for a reason ☠️", "Export now or be remembered fondly 🕯️",
        "Client varaan. Odi oliyaadha, export pannu 🔪", "Ship it, or we ship flowers 💐", "Yaman kooda extension tharuvaan, client thara maataan 💀"
    )
    val weekly = listOf(
        "Come identify the body of work 🧟", "You survived. The hours didn't ⚰️", "Autopsy report is in. Cause: revisions 🩻",
        "Vaaram mudinjudhu, nee innum mudiyala 💀", "See where your life went this week 🪦", "Tomorrow you may rest in peace. One day only 🕯️"
    )
}


/** Dark humour can be turned off. Alerts then say only the facts, and quotes stay light. */
object Mood {
    private val dark = Regex("[☠💀⚰🪦👻🧟🔪🩸🕯🥀💐🖥]|\\b(dead|death|die|dying|killed|hell|funeral|grave|bury|corrupt|will just|taxes|exes|saavu|soul|ancestors|get rich|skeletons|zombies|all end|afterlife|spine|holy water)\\b", RegexOption.IGNORE_CASE)
    private fun prefs(context: Context) = context.getSharedPreferences("mood", Context.MODE_PRIVATE)
    fun isDark(context: Context) = prefs(context).getBoolean("dark", true)
    fun setDark(context: Context, on: Boolean) = prefs(context).edit().putBoolean("dark", on).apply()
    fun fits(line: String, context: Context) = isDark(context) || !dark.containsMatchIn(line)
    fun line(context: Context, lines: List<String>) = if (isDark(context)) lines.random() else ""
}
