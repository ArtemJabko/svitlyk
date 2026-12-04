package ua.rienquunreve.svitlyk.data.provider

import ua.rienquunreve.svitlyk.domain.model.LocalizedText
import ua.rienquunreve.svitlyk.domain.model.Region

/** All regions the app knows about, in display order. */
class ProviderRegistry(val providers: List<ScheduleProvider>) {
    private val byId = providers.associateBy { it.id }

    val regions: List<Region> get() = providers.map { it.region }

    operator fun get(regionId: String): ScheduleProvider? = byId[regionId]

    fun region(regionId: String): Region? = byId[regionId]?.region

    companion object {
        fun demoRegions(): List<Region> = listOf(
            demo("kyiv", LocalizedText("Київ", "Kyiv", "Киев"), LocalizedText("ДТЕК Київські електромережі", "DTEK Kyiv Electric Networks", "ДТЭК Киевские электросети")),
            demo("lviv", LocalizedText("Львівська область", "Lviv region", "Львовская область"), LocalizedText("Львівобленерго", "Lvivoblenergo", "Львовоблэнерго")),
            demo("odesa", LocalizedText("Одеська область", "Odesa region", "Одесская область"), LocalizedText("ДТЕК Одеські електромережі", "DTEK Odesa Electric Networks", "ДТЭК Одесские электросети")),
        )

        private fun demo(id: String, name: LocalizedText, operator: LocalizedText) = Region(
            id = id,
            name = name,
            operator = operator,
            groupHint = LocalizedText(
                "Номер черги (групи) вказаний у платіжці або на сайті обленерго за вашою адресою.",
                "Your queue (group) number is printed on your bill or can be found by address on the operator's website.",
                "Номер очереди (группы) указан в платёжке или на сайте облэнерго по вашему адресу.",
            ),
            lookupUrl = null,
            isDemo = true,
        )
    }
}
