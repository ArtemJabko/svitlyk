package ua.rienquunreve.svitlyk.data.provider

import ua.rienquunreve.svitlyk.domain.model.LocalizedText
import ua.rienquunreve.svitlyk.domain.model.Region

/** All regions the app knows about, in display order. */
class ProviderRegistry(val providers: List<ScheduleProvider>) {
    private val byId = providers.associateBy { it.id }

    val regions: List<Region> get() = providers.map { it.region }

    operator fun get(regionId: String): ScheduleProvider? = byId[regionId]

    fun region(regionId: String): Region? = byId[regionId]?.region

    /** Returns the official YASNO address-lookup config if [regionId] is backed by YASNO. */
    fun yasnoLookupConfig(regionId: String): YasnoLookupConfig? {
        val provider = byId[regionId] ?: return null
        return when (provider) {
            is YasnoProvider -> provider.lookupConfig
            is CompositeScheduleProvider -> (provider.primary as? YasnoProvider)?.lookupConfig
            else -> null
        }
    }

    companion object {
        private const val OUTAGE_DATA_UA = "https://raw.githubusercontent.com/uapowerguardkit/outage-data-ua/main/data"
        private const val OUTAGE_DATA_IF = "https://raw.githubusercontent.com/samokisha/outage-data-if/main/data/ivano-frankivsk.json"
        private const val GPV_ZOE = "https://raw.githubusercontent.com/milkmann/gpv-zoe-zaporizhzhia/main/data/Zaporizhzhiaoblenergo.json"
        private const val OE_OUTAGE_DATA = "https://raw.githubusercontent.com/yaroslav2901/OE_OUTAGE_DATA/main/data"

        private val DEFAULT_HINT = LocalizedText(
            uk = "Номер черги (групи) можна дізнатися за вашою адресою на сайті обленерго або у платіжці.",
            en = "You can find your queue (group) number by address on the operator's website or on your electricity bill.",
            ru = "Номер очереди (группы) можно узнать по вашему адресу на сайте облэнерго или в платёжке.",
        )

        private val YASNO_HINT = LocalizedText(
            uk = "Скористайтеся пошуком за адресою нижче або оберіть номер черги зі списку.",
            en = "Use the built-in address search below or pick your queue directly from the list.",
            ru = "Воспользуйтесь поиском по адресу ниже или выберите номер очереди из списка.",
        )

        /**
         * Builds the Tier 1 production registry: 9 regions (10 DSOs) backed exclusively by
         * official public APIs and MIT-licensed open-data mirrors, plus an offline Demo region.
         */
        fun production(http: HttpFetcher): ProviderRegistry {
            val kyivRegion = Region(
                id = "kyiv",
                name = LocalizedText("м. Київ", "Kyiv", "г. Киев"),
                operator = LocalizedText("ДТЕК Київські електромережі", "DTEK Kyiv Electric Networks", "ДТЭК Киевские электросети"),
                groupHint = YASNO_HINT,
                lookupUrl = "https://www.dtek-kem.com.ua/ua/shutdowns",
            )
            val kyivOblastRegion = Region(
                id = "kyiv_oblast",
                name = LocalizedText("Київська область", "Kyiv Oblast", "Киевская область"),
                operator = LocalizedText("ДТЕК Київські регіональні електромережі", "DTEK Kyiv Regional Electric Networks", "ДТЭК Киевские региональные электросети"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://www.dtek-krem.com.ua/ua/shutdowns",
            )
            val dniproDnemRegion = Region(
                id = "dnipro_dnem",
                name = LocalizedText("Дніпропетровська обл. (ДТЕК ДнЕМ)", "Dnipropetrovsk Oblast (DTEK DnEM)", "Днепропетровская обл. (ДТЭК ДнЭМ)"),
                operator = LocalizedText("ДТЕК Дніпровські електромережі", "DTEK Dnipro Electric Networks", "ДТЭК Днепровские электросети"),
                groupHint = YASNO_HINT,
                lookupUrl = "https://www.dtek-dnem.com.ua/ua/shutdowns",
            )
            val dniproCekRegion = Region(
                id = "dnipro_cek",
                name = LocalizedText("Дніпропетровська обл. (ЦЕК)", "Dnipropetrovsk Oblast (CEK)", "Днепропетровская обл. (ЦЭК)"),
                operator = LocalizedText("ПрАТ «ПЕЕМ «ЦЕК»", "PEEM CEK", "ЧАО «ПЭЭМ «ЦЭК»"),
                groupHint = YASNO_HINT,
                lookupUrl = "https://cek.dp.ua/index.php/cpojivaham/pobutovi-spozhyvachi/viznachennya-chergy.html",
            )
            val odesaRegion = Region(
                id = "odesa",
                name = LocalizedText("Одеська область", "Odesa Oblast", "Одесская область"),
                operator = LocalizedText("ДТЕК Одеські електромережі", "DTEK Odesa Electric Networks", "ДТЭК Одесские электросети"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://www.dtek-oem.com.ua/ua/shutdowns",
            )
            val lvivRegion = Region(
                id = "lviv",
                name = LocalizedText("Львівська область", "Lviv Oblast", "Львовская область"),
                operator = LocalizedText("ПрАТ «Львівобленерго»", "Lvivoblenergo", "ЧАО «Львовоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://poweron.loe.lviv.ua/",
            )
            val ivanoFrankivskRegion = Region(
                id = "ivano_frankivsk",
                name = LocalizedText("Івано-Франківська область", "Ivano-Frankivsk Oblast", "Ивано-Франковская область"),
                operator = LocalizedText("АТ «Прикарпаттяобленерго»", "Prykarpattyaoblenergo", "АО «Прикарпатьеоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://svitlo.oe.if.ua/",
            )
            val mykolaivRegion = Region(
                id = "mykolaiv",
                name = LocalizedText("Миколаївська область", "Mykolaiv Oblast", "Николаевская область"),
                operator = LocalizedText("АТ «Миколаївобленерго»", "Mykolaivoblenergo", "АО «Николаевоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://off.energy.mk.ua/",
            )
            val zaporizhzhiaRegion = Region(
                id = "zaporizhzhia",
                name = LocalizedText("Запорізька область", "Zaporizhzhia Oblast", "Запорожская область"),
                operator = LocalizedText("ПАТ «Запоріжжяобленерго»", "Zaporizhzhiaoblenergo", "ПАО «Запорожьеоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://www.zoe.com.ua/outage/",
            )
            val chernivtsiRegion = Region(
                id = "chernivtsi",
                name = LocalizedText("Чернівецька область", "Chernivtsi Oblast", "Черновицкая область"),
                operator = LocalizedText("АТ «Чернівціобленерго»", "Chernivtsioblenergo", "АО «Черновцыоблэнерго»"),
                groupHint = LocalizedText(
                    uk = "У Чернівецькій області діють 12 груп (1–12). Перевірте свою групу на сайті Чернівціобленерго.",
                    en = "Chernivtsi Oblast uses 12 numbered groups (1–12). Check your group on the operator's website.",
                    ru = "В Черновицкой области действуют 12 групп (1–12). Проверьте свою группу на сайте Черновцыоблэнерго.",
                ),
                lookupUrl = "https://oblenergo.cv.ua/shutdowns/",
            )
            val cherkasyRegion = Region(
                id = "cherkasy",
                name = LocalizedText("Черкаська область", "Cherkasy Oblast", "Черкасская область"),
                operator = LocalizedText("ПАТ «Черкасиобленерго»", "Cherkasyoblenergo", "ПАО «Черкассыоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://cherkasyoblenergo.com/off",
            )
            val kharkivRegion = Region(
                id = "kharkiv",
                name = LocalizedText("Харківська область", "Kharkiv Oblast", "Харьковская область"),
                operator = LocalizedText("АТ «Харківобленерго»", "Kharkivoblenergo", "АО «Харьковоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://oblenergo.kharkov.ua/uk/gaoinfo",
            )
            val poltavaRegion = Region(
                id = "poltava",
                name = LocalizedText("Полтавська область", "Poltava Oblast", "Полтавская область"),
                operator = LocalizedText("АТ «Полтаваобленерго»", "Poltavaoblenergo", "АО «Полтаваоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://www.poe.pl.ua/disconnection/power-outages/",
            )
            val ternopilRegion = Region(
                id = "ternopil",
                name = LocalizedText("Тернопільська область", "Ternopil Oblast", "Тернопольская область"),
                operator = LocalizedText("ВАТ «Тернопільобленерго»", "Ternopiloblenergo", "ОАО «Тернопольоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://poweron.toe.com.ua/",
            )
            val khmelnytskyiRegion = Region(
                id = "khmelnytskyi",
                name = LocalizedText("Хмельницька область", "Khmelnytskyi Oblast", "Хмельницкая область"),
                operator = LocalizedText("АТ «Хмельницькобленерго»", "Khmelnytskoblenergo", "АО «Хмельницкоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://hoe.com.ua/page/pogodinni-vidkljuchennja",
            )
            val rivneRegion = Region(
                id = "rivne",
                name = LocalizedText("Рівненська область", "Rivne Oblast", "Ровенская область"),
                operator = LocalizedText("ПрАТ «Рівнеобленерго»", "Rivneoblenergo", "ЧАО «Ровнооблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://www.roe.vsei.ua/disconnections",
            )
            val chernihivRegion = Region(
                id = "chernihiv",
                name = LocalizedText("Чернігівська область", "Chernihiv Oblast", "Черниговская область"),
                operator = LocalizedText("АТ «Чернігівобленерго»", "Chernihivoblenergo", "АО «Черниговоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://chernihivoblenergo.com.ua/blackouts",
            )
            val zakarpattiaRegion = Region(
                id = "zakarpattia",
                name = LocalizedText("Закарпатська область", "Zakarpattia Oblast", "Закарпатская область"),
                operator = LocalizedText("ПрАТ «Закарпаттяобленерго»", "Zakarpattiaoblenergo", "ЧАО «Закарпатьеоблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://zakarpat.energy/customers/break-in-electricity-supply/schedule/",
            )
            val zhytomyrRegion = Region(
                id = "zhytomyr",
                name = LocalizedText("Житомирська область", "Zhytomyr Oblast", "Житомирская область"),
                operator = LocalizedText("АТ «Житомиробленерго»", "Zhytomyroblenergo", "АО «Житомироблэнерго»"),
                groupHint = DEFAULT_HINT,
                lookupUrl = "https://www.ztoe.com.ua/unhooking-search.php",
            )
            val demoRegion = FakeScheduleProvider.DEMO_REGION.copy(
                name = LocalizedText("Демо-регіон (офлайн)", "Demo region (offline)", "Демо-регион (офлайн)"),
            )

            return ProviderRegistry(
                listOf(
                    // 1. Kyiv city (YASNO primary + outage-data-ua MIT fallback)
                    CompositeScheduleProvider(
                        primary = YasnoProvider(
                            region = kyivRegion,
                            lookupConfig = YasnoLookupConfig(yasnoRegionId = 25, dsoId = 902, hasCities = false),
                            fallbackGroupIds = YasnoProvider.KYIV_DEFAULT_GROUPS,
                            http = http,
                        ),
                        fallback = DtekJsonMirrorProvider(
                            region = kyivRegion,
                            feedUrl = "$OUTAGE_DATA_UA/kyiv.json",
                            sourceName = "outage-data-ua (MIT)",
                            fallbackGroupIds = YasnoProvider.KYIV_DEFAULT_GROUPS,
                            http = http,
                        ),
                    ),
                    // 2. Kyiv Oblast (outage-data-ua MIT)
                    DtekJsonMirrorProvider(
                        region = kyivOblastRegion,
                        feedUrl = "$OUTAGE_DATA_UA/kyiv-region.json",
                        sourceName = "outage-data-ua (MIT)",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 3. Dnipropetrovsk Oblast — DTEK DnEM (YASNO primary + outage-data-ua MIT fallback)
                    CompositeScheduleProvider(
                        primary = YasnoProvider(
                            region = dniproDnemRegion,
                            lookupConfig = YasnoLookupConfig(yasnoRegionId = 3, dsoId = 301, hasCities = true),
                            fallbackGroupIds = YasnoProvider.DNIPRO_DNEM_DEFAULT_GROUPS,
                            http = http,
                        ),
                        fallback = DtekJsonMirrorProvider(
                            region = dniproDnemRegion,
                            feedUrl = "$OUTAGE_DATA_UA/dnipro.json",
                            sourceName = "outage-data-ua (MIT)",
                            fallbackGroupIds = YasnoProvider.DNIPRO_DNEM_DEFAULT_GROUPS,
                            http = http,
                        ),
                    ),
                    // 4. Dnipropetrovsk Oblast — CEK (YASNO)
                    YasnoProvider(
                        region = dniproCekRegion,
                        lookupConfig = YasnoLookupConfig(yasnoRegionId = 3, dsoId = 303, hasCities = true),
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 5. Odesa Oblast (outage-data-ua MIT)
                    DtekJsonMirrorProvider(
                        region = odesaRegion,
                        feedUrl = "$OUTAGE_DATA_UA/odesa.json",
                        sourceName = "outage-data-ua (MIT)",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 6. Lviv Oblast (LOE official API + OE_OUTAGE_DATA fallback)
                    CompositeScheduleProvider(
                        primary = LoeLvivProvider(region = lvivRegion, http = http),
                        fallback = DtekJsonMirrorProvider(
                            region = lvivRegion,
                            feedUrl = "$OE_OUTAGE_DATA/Lvivoblenerho.json",
                            sourceName = "OE_OUTAGE_DATA",
                            fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                            http = http,
                        ),
                    ),
                    // 7. Cherkasy Oblast (OE_OUTAGE_DATA)
                    DtekJsonMirrorProvider(
                        region = cherkasyRegion,
                        feedUrl = "$OE_OUTAGE_DATA/Cherkasyoblenergo.json",
                        sourceName = "OE_OUTAGE_DATA",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 8. Kharkiv Oblast (OE_OUTAGE_DATA)
                    DtekJsonMirrorProvider(
                        region = kharkivRegion,
                        feedUrl = "$OE_OUTAGE_DATA/Kharkivoblenerho.json",
                        sourceName = "OE_OUTAGE_DATA",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 9. Poltava Oblast (OE_OUTAGE_DATA)
                    DtekJsonMirrorProvider(
                        region = poltavaRegion,
                        feedUrl = "$OE_OUTAGE_DATA/Poltavaoblenergo.json",
                        sourceName = "OE_OUTAGE_DATA",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 10. Ivano-Frankivsk Oblast (Prykarpattya official API + outage-data-if MIT fallback)
                    CompositeScheduleProvider(
                        primary = PrykarpattiaProvider(region = ivanoFrankivskRegion, http = http),
                        fallback = DtekJsonMirrorProvider(
                            region = ivanoFrankivskRegion,
                            feedUrl = OUTAGE_DATA_IF,
                            sourceName = "outage-data-if (MIT)",
                            fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                            http = http,
                        ),
                    ),
                    // 11. Mykolaiv Oblast (Mykolaivoblenergo official REST API)
                    MykolaivProvider(region = mykolaivRegion, http = http),
                    // 12. Zaporizhzhia Oblast (gpv-zoe-zaporizhzhia MIT + OE_OUTAGE_DATA fallback)
                    CompositeScheduleProvider(
                        primary = DtekJsonMirrorProvider(
                            region = zaporizhzhiaRegion,
                            feedUrl = GPV_ZOE,
                            sourceName = "gpv-zoe-zaporizhzhia (MIT)",
                            fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                            http = http,
                        ),
                        fallback = DtekJsonMirrorProvider(
                            region = zaporizhzhiaRegion,
                            feedUrl = "$OE_OUTAGE_DATA/Zaporizhzhiaoblenergo.json",
                            sourceName = "OE_OUTAGE_DATA",
                            fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                            http = http,
                        ),
                    ),
                    // 13. Chernivtsi Oblast (Chernivtsioblenergo official HTML)
                    ChernivtsiHtmlProvider(region = chernivtsiRegion, http = http),
                    // 14. Ternopil Oblast (OE_OUTAGE_DATA)
                    DtekJsonMirrorProvider(
                        region = ternopilRegion,
                        feedUrl = "$OE_OUTAGE_DATA/Ternopiloblenerho.json",
                        sourceName = "OE_OUTAGE_DATA",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 15. Khmelnytskyi Oblast (OE_OUTAGE_DATA)
                    DtekJsonMirrorProvider(
                        region = khmelnytskyiRegion,
                        feedUrl = "$OE_OUTAGE_DATA/Khmelnytskoblenerho.json",
                        sourceName = "OE_OUTAGE_DATA",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 16. Rivne Oblast (OE_OUTAGE_DATA)
                    DtekJsonMirrorProvider(
                        region = rivneRegion,
                        feedUrl = "$OE_OUTAGE_DATA/Rivneoblenergo.json",
                        sourceName = "OE_OUTAGE_DATA",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 17. Chernihiv Oblast (OE_OUTAGE_DATA)
                    DtekJsonMirrorProvider(
                        region = chernihivRegion,
                        feedUrl = "$OE_OUTAGE_DATA/Chernihivoblenergo.json",
                        sourceName = "OE_OUTAGE_DATA",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 18. Zakarpattia Oblast (OE_OUTAGE_DATA)
                    DtekJsonMirrorProvider(
                        region = zakarpattiaRegion,
                        feedUrl = "$OE_OUTAGE_DATA/Zakarpattiaoblenerho.json",
                        sourceName = "OE_OUTAGE_DATA",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 19. Zhytomyr Oblast (OE_OUTAGE_DATA)
                    DtekJsonMirrorProvider(
                        region = zhytomyrRegion,
                        feedUrl = "$OE_OUTAGE_DATA/Zhytomyroblenergo.json",
                        sourceName = "OE_OUTAGE_DATA",
                        fallbackGroupIds = YasnoProvider.STANDARD_12_GROUPS,
                        http = http,
                    ),
                    // 20. Offline Demo mode for testing / reviewers without network
                    FakeScheduleProvider(region = demoRegion),
                ),
            )
        }
    }
}
