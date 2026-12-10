"""Hellcraft's voice lines: what the characters say, spoken (ElevenLabs text to speech, model eleven_v4).

A line is voiced when its text is exactly a line the mod puts in the message box (net/Dialogue: a guardian's or Lucifer's
speech). The client plays the clip as the line comes up in the box (client/dialogue/DialogueHud, sound/VoiceLines), so the
voice and the words arrive together and lines never talk over each other. A line the code changes, or one with a name in
it, simply goes unvoiced: tools/audio/build_voices.py checks every text below still appears in the Java sources.

    VOICES[character] = (ElevenLabs voice id, its library name, how the character speaks: tags put before every line,
                         semitones the clip is pitched down in build_voices.py)
    LINES = [(character, text the box shows, optional: what is spoken instead, with its own tags)]

The takes are fetched into tools/audio/cache/voice/<character>/<slug>.mp3 (not in git; manifest.txt has their ids).
"""

# lines the code builds (a number or a prefix put in): build_voices.py checks these against the patterns, not the sources
COMPOSED = [r"Circle [2-9]! Down with thee!", r"Thou art changed, soul\. .*"]


def spoken(line):
    """What the voice is given for a line: its own spoken text, or the character's tags (shouted when the line is) and the text."""
    character, text = line[0], line[1]
    if len(line) > 2:
        return line[2]
    tags = VOICES[character][2]
    if text.upper() == text or text.endswith("!"):
        tags = ("[deep voice] " if character == "emperor" else "") + "[shouting]"
    return f"{tags} {text}"


VOICES = {
    # the Fallen Seraph: beautiful, calm, contemptuous; and the Emperor in the ice, the same voice pitched down
    "lucifer": ("NxGA8X3YhTrnf3TRQf6Q", "Jerry B. - Dark Villain", "[calm] [contemptuous]", 0),
    "emperor": ("NxGA8X3YhTrnf3TRQf6Q", "Jerry B. - Dark Villain", "[deep voice] [menacing]", 4),
    "minos": ("OLapzOL4GdEnp4VnFKYr", "Aragorn - Deep, Cinematic", "[stern]", 1),
    "plutus": ("m2FyY53BxwLLDu7VNDFb", "Wendell - Grizzley troll character", "[greedy]", 0),
    "phlegyas": ("64e50XXJxkPFLOUPt8qE", "Krueger - American, Dark and Tough", "[raspy]", 0),
    "furies": ("ahuwlnygfGOZ2gufNQh7", "Moriana - Dark, Seductive, Dangerous", "[menacing]", 0),
    "farinata": ("Qnp3tqhQHIbPOCt45v0T", "Giles - Aristocratic British Narrator", "[proudly]", 0),
    "geryon": ("N2lVS1w4EtoT3dr4eOWO", "Callum - Husky Trickster", "[smoothly]", 0),
    "vulcan": ("KTAbPR4QFlhaTpde6md8", "Bloodgrin VF - Evil, Demonic Villain", "[booming]", 0),
    "seraph": ("36vXZVpHB6kztsgZIQYZ", "Aurora - British female resonant, wise", "[serenely]", 0),
    "malacoda": ("orASQhpwBqekbsFnmI9m", "Nib - Mischievous Goblin", "[mischievously]", 0),
}

LINES = [
    ("lucifer", "Peace. Lower thy blade, pilgrim."),
    ("lucifer", "I am not thy enemy. I was the brightest of them all, and I am still the most beautiful thing in this place."),
    ("lucifer", "Stay with me here, where it is quiet. There is nothing above but more judgement."),
    ("lucifer", "Hold still."),
    ("lucifer", "Gently now."),
    ("lucifer", "Thou art tired. Rest."),
    ("lucifer", "Behold my wings."),
    ("lucifer", "Six wings, and still the most beautiful."),
    ("lucifer", "Bow."),
    ("lucifer", "Fall with me!"),
    ("lucifer", "I was the Morning Star. Watch the stars come down."),
    ("lucifer", "Look up."),
    ("lucifer", "Here."),
    ("lucifer", "Too slow."),
    ("lucifer", "Behind thee? No. HERE."),
    ("lucifer", "Once. Twice. And-"),
    ("lucifer", "Dance with me."),
    ("lucifer", "Keep up."),
    ("lucifer", "Wait for it."),
    ("lucifer", "Patience was never thy virtue."),
    ("lucifer", "Not yet..."),
    ("lucifer", "From the height of Heaven I fell. FEEL it."),
    ("lucifer", "Look up, little soul."),
    ("lucifer", "As I fell, so shalt thou."),
    ("lucifer", "Strike, then."),
    ("lucifer", "Go on. I am open."),
    ("lucifer", "I wait."),
    ("lucifer", "Fool."),
    ("lucifer", "I said: STRIKE."),
    ("lucifer", "As I thought."),
    ("lucifer", "Behind thee."),
    ("lucifer", "Here. No- here."),
    ("lucifer", "Light is quicker than thou."),
    ("lucifer", "How... dare...", "[pained] [breathless] How... dare..."),
    ("lucifer", "On my knees? AGAIN?", "[pained] On my knees? AGAIN?"),
    ("lucifer", "No- not again-", "[pained] [breathless] No- not again-"),
    ("lucifer", "ENOUGH!"),
    ("lucifer", "Thou darest wound ME? The Morning Star?", "[furious] Thou darest wound ME? The Morning Star?"),
    ("lucifer", "Judas! Brutus! Cassius! RISE, AND FEED!"),
    ("emperor", "...So be it."),
    ("emperor", "Thou wouldst see me as I am? LOOK DOWN."),
    ("emperor", "The mountain thou hast been walking toward... was ME."),
    ("emperor", "BE CRUSHED!"),
    ("emperor", "Down, worm!"),
    ("emperor", "I cannot rise. But I can REACH."),
    ("emperor", "Judas has room for company!"),
    ("emperor", "Into the mouth, TRAITOR!"),
    ("emperor", "I shall chew thee for eternity."),
    ("emperor", "The wind of my wings froze all of Cocytus!"),
    ("emperor", "BE STILL!"),
    ("emperor", "Six wings, and I cannot fly. FEEL THEM!"),
    ("emperor", "Six eyes weep... and still I cannot rise.", "[deep voice] [sad] Six eyes weep... and still I cannot rise."),
    ("emperor", "Drown in my tears.", "[deep voice] [sad] Drown in my tears."),
    ("emperor", "Weep with me, heart-thief.", "[deep voice] [sad] Weep with me, heart-thief."),
    ("emperor", "AWAY!"),
    ("emperor", "Thou art an insect on my ice."),
    ("emperor", "Begone from my sight!"),
    ("emperor", "Between my hands!"),
    ("emperor", "I shall crush thee like a moth."),
    ("emperor", "CLOSER."),
    ("emperor", "Hands AND wings, little soul. Which wilt thou flee?"),
    ("emperor", "I have six wings and two hands. COUNT THEM!"),
    ("emperor", "All of me, at once!"),
    ("emperor", "Stand off from me, then. The ice will find thee."),
    ("emperor", "Cowards freeze from above."),
    ("emperor", "Come closer, or be buried."),
    ("emperor", "I... cannot... rise...", "[deep voice] [breathless] I... cannot... rise..."),
    ("emperor", "The ice- it holds me-", "[deep voice] [breathless] The ice- it holds me-"),
    ("emperor", "No- NO-", "[deep voice] [breathless] No- NO-"),
    ("emperor", "Thou bleedest the Emperor? Then BLEED WITH ME!"),
    ("emperor", "All three faces see thee now."),
    ("emperor", "Impossible... bested by a thing of dirt...", "[deep voice] [tired] Impossible... bested by a thing of dirt..."),
    ("emperor", "The ice... takes me. It always takes me.", "[deep voice] [tired] The ice... takes me. It always takes me."),
    ("emperor", "Go, then. Climb. Thou shalt see the stars again. I never shall.", "[deep voice] [sad] Go, then. Climb. Thou shalt see the stars again. I never shall."),
    ("lucifer", "Another heart for the ice."),
    ("lucifer", "Is that all thy borrowed blood could buy?"),
    ("lucifer", "Rest. The ice is patient."),
    ("lucifer", "Hah! AGAIN!"),
    ("lucifer", "A scratch!"),
    ("lucifer", "Thou bleedest me? Good. GOOD!"),
    ("lucifer", "Insolent WORM!"),
    ("lucifer", "Thou... blocked ME?"),
    ("lucifer", "Impudence!"),
    ("lucifer", "A shield. How very mortal."),
    ("lucifer", "Crawl back to thy circle, worm."),

    # Minos (intro, fight, death, the judgement of souls)
    ("minos", "O thou who comest to the dolorous hospice, beware how thou enterest, and in whom thou trustest!"),
    ("minos", "Judged... by the judged. Go down, then. The circles are waiting.", "[tired] Judged... by the judged. Go down, then. The circles are waiting."),
    ("minos", "Thy sentence is MINE to give!"),
    ("minos", "Stand for judgement!"),
    ("minos", "Around and around... how many circles for thee?"),
    ("minos", "ENOUGH! I have judged a thousand thousand souls. I will judge you ALL!"),
    ("minos", "Thou... DARE?!"),
    ("minos", "ALL of you! Down, down, DOWN!"),
    ("minos", "Circle 2! Down with thee!"),
    ("minos", "Circle 3! Down with thee!"),
    ("minos", "Circle 4! Down with thee!"),
    ("minos", "Circle 5! Down with thee!"),
    ("minos", "Circle 6! Down with thee!"),
    ("minos", "Circle 7! Down with thee!"),
    ("minos", "Circle 8! Down with thee!"),
    ("minos", "Circle 9! Down with thee!"),
    ("minos", "Stand, all of you. Be judged."),
    ("minos", "AAH! Insolent!"),
    ("minos", "Go, then. Thy circle awaits."),
    ("minos", "Go down, then. Every sentence I ever passed fell to the one at the bottom."),
    ("minos", "Once, and no more. Limbo: too little done to be damned for any of it."),
    ("minos", "Twice the tail. Lust. The wind will carry thee."),
    ("minos", "Three times the tail. Gluttony. Lie down in the rain with the hogs."),
    ("minos", "Four times the tail. Greed. Go and push thy weights, hoarder."),
    ("minos", "Five times the tail. Wrath. The Styx is thick with thy kind."),
    ("minos", "Six times the tail. Heresy. A burning tomb is kept for thee."),
    ("minos", "Seven times the tail. Violence. The river of blood boils for thee."),
    ("minos", "Eight times the tail. Fraud. Malebolge will know thee."),
    ("minos", "NINE TIMES THE TAIL! TREACHERY! THE ICE OF COCYTUS FOR THEE!"),
    ("minos", "Thou art changed, soul. Once, and no more. Limbo: too little done to be damned for any of it."),
    ("minos", "Thou art changed, soul. Twice the tail. Lust. The wind will carry thee."),
    ("minos", "Thou art changed, soul. Three times the tail. Gluttony. Lie down in the rain with the hogs."),
    ("minos", "Thou art changed, soul. Four times the tail. Greed. Go and push thy weights, hoarder."),
    ("minos", "Thou art changed, soul. Five times the tail. Wrath. The Styx is thick with thy kind."),
    ("minos", "Thou art changed, soul. Six times the tail. Heresy. A burning tomb is kept for thee."),
    ("minos", "Thou art changed, soul. Seven times the tail. Violence. The river of blood boils for thee."),
    ("minos", "Thou art changed, soul. Eight times the tail. Fraud. Malebolge will know thee."),
    ("minos", "Thou art changed, soul. NINE TIMES THE TAIL! TREACHERY! THE ICE OF COCYTUS FOR THEE!"),

    # Plutus
    ("plutus", "Pape Satàn, pape Satàn aleppe!", "[gibbering] Pápe Satàn, pápe Satàn, alèppe!"),
    ("plutus", "MINE!"),
    ("plutus", "All of it, MINE! Every last coin!"),
    ("plutus", "Hoarders! Wasters! I'll have it back!"),
    ("plutus", "PAPE SATÀN, PAPE SATÀN ALEPPE!", "[shouting] Pápe Satàn, pápe Satàn, alèppe!"),
    ("plutus", "Roll, wasters! Push, hoarders! Forever!"),
    ("plutus", "THIEVES! You'd take what is MINE? Then take ALL of it!"),
    ("plutus", "My... my GOLD!", "[crying] My... my GOLD!"),
    ("plutus", "Pape Satàn, pape Satàn aleppe! He will have back all you took from me.",
     "[gibbering] Pápe Satàn, pápe Satàn, alèppe! [whispers] He will have back all you took from me."),

    # Phlegyas
    ("phlegyas", "Now art thou arrived, fell soul!"),
    ("phlegyas", "Into the mire with thee!"),
    ("phlegyas", "Row, row, ye wrathful!"),
    ("phlegyas", "Drown in thy wrath!"),
    ("phlegyas", "Thou! Thou art one of them!"),
    ("phlegyas", "Rise, ye sullen! Take them down!"),
    ("phlegyas", "Dis! DIS! Thy gates shall never open for these!"),
    ("phlegyas", "Ngh... a pilgrim, then?", "[pained] Ngh... a pilgrim, then?"),
    ("phlegyas", "Ferry them to Dis, he said. All of them, to Dis. And who will ferry me?", "[bitter] Ferry them to Dis, he said. All of them, to Dis. And who will ferry me?"),

    # the Furies
    ("furies", "Venga Medusa! We'll make him stone!", "[shrieking] Venga Medusa! We'll make him stone!"),
    ("furies", "Tear! Rend! Let them drown in it!", "[shrieking] Tear! Rend! Let them drown in it!"),
    ("furies", "Venga Medusa! Sì 'l farem di smalto!", "[shrieking] Venga Medusa! Sì 'l farem di smalto!"),
    ("furies", "Medusa! Come, turn them to stone! ...Then let HIM freeze them, as stone could not."),

    # Farinata
    ("farinata", "Who were thine ancestors?"),
    ("farinata", "Exile! As they exiled me!"),
    ("farinata", "Florence! Thou shalt not have me twice!"),
    ("farinata", "Hm. Thou art not without breeding."),
    ("farinata", "Thy people learned not that art well!"),
    ("farinata", "I scattered thy fathers twice!"),
    ("farinata", "I rose from my tomb to watch you pass. You will not rise from his ice so easily."),

    # Geryon
    ("geryon", "Peace, pilgrims. I mean you no harm. Come closer.", "[warmly] Peace, pilgrims. I mean you no harm. Come closer."),
    ("geryon", "Be still. It will only sting once.", "[softly] Be still. It will only sting once."),
    ("geryon", "Which face is mine? Which is thine?"),
    ("geryon", "Enough of courtesy! See my true colours!"),
    ("geryon", "Fraud carried you this far. Fraud waits at the bottom too, and it wears a lovely face."),

    # Vulcan
    ("vulcan", "Who comes to my forge unbidden? I made the thunderbolts of Jove. I will unmake you."),
    ("vulcan", "Stand still upon my anvil!"),
    ("vulcan", "Drink the iron of my crucible!"),
    ("vulcan", "Come here, to the anvil."),
    ("vulcan", "Up, my smiths! There is work at the anvil!"),
    ("vulcan", "ENOUGH! The forge itself will burn you!"),
    ("vulcan", "I forged the chains that hold the giants. The ice that holds HIM, no smith made."),

    # the Seraph of the Primum Mobile
    ("seraph", "Holy, holy, holy. You who came up out of the dark: show me what you have become."),
    ("seraph", "Burn, and be made clean."),
    ("seraph", "Lo, this hath touched thy lips."),
    ("seraph", "Look upon me, if you can."),
    ("seraph", "Come down, you who never fell."),
    ("seraph", "You have climbed far. Now see the heavens turn."),

    # Malacoda, the Malebranche's captain
    ("malacoda", "Well met, pilgrims! You can't go on: the bridge over the next ditch fell down long ago. But follow me along this ridge and I'll show you another that's whole.",
     "[mischievously] Well met, pilgrims! You can't go on: the bridge over the next ditch fell down long ago. But follow me along this ridge and I'll show you another that's whole."),
    ("malacoda", "This way, this way. My boys will see you safe.", "[mischievously] This way, this way. My boys will see you safe."),
    ("malacoda", "Ha! There's no bridge here, and there never was. At them, my Malebranche!",
     "[laughs] Ha! There's no bridge here, and there never was. [shouting] At them, my Malebranche!"),
]
