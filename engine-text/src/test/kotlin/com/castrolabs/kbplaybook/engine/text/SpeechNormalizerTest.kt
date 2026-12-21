package com.castrolabs.kbplaybook.engine.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpeechNormalizerTest {
    private val n = SpeechNormalizer()
    private fun say(s: String, norm: SpeechNormalizer = n) = norm.normalize(s).text.lowercase()

    /** Los once ejemplos obligatorios del pedido de la fase 9.1. */
    @Test
    fun ejemplosObligatorios() {
        assertEquals("mil quinientos veintiséis", say("1526"))
        assertEquals("año mil ochocientos diez", say("Año 1810"))
        assertEquals("un millón quinientos mil", say("1.500.000"))
        assertEquals("tres coma catorce", say("3,14"))
        assertEquals("veinticinco por ciento", say("25%"))
        assertEquals("siglo diecinueve", say("Siglo XIX"))
        assertEquals("felipe segundo", say("Felipe II"))
        assertEquals("veinticinco de mayo de mil ochocientos diez", say("25/05/1810"))
        assertEquals("ciento veinte kilómetros por hora", say("120 km/h"))
        assertEquals("cinco miligramos", say("5 mg"))
        assertEquals("doctor pérez", say("Dr. Pérez"))
    }

    @Test
    fun numerosAMitadDeFrase() {
        // Los mismos casos que SpeechNormalizerDeviceTest (en Android las regex de ICU se comportan distinto con índices).
        assertEquals("nació en mil quinientos veintiséis.", say("Nació en 1526."))
        assertEquals("el año mil ochocientos diez cambió todo.", say("El Año 1810 cambió todo."))
        assertEquals("costó un millón quinientos mil pesos.", say("Costó 1.500.000 pesos."))
        assertEquals("vale tres coma catorce aproximadamente.", say("Vale 3,14 aproximadamente."))
        assertEquals("subió un veinticinco por ciento este año.", say("Subió un 25% este año."))
        assertEquals("era el siglo diecinueve en europa.", say("Era el Siglo XIX en Europa."))
        assertEquals("reinaba felipe segundo entonces.", say("Reinaba Felipe II entonces."))
        assertEquals("ocurrió el veinticinco de mayo de mil ochocientos diez en buenos aires.", say("Ocurrió el 25/05/1810 en Buenos Aires."))
        assertEquals("iba a ciento veinte kilómetros por hora por la ruta.", say("Iba a 120 km/h por la ruta."))
        assertEquals("tomó cinco miligramos por día.", say("Tomó 5 mg por día."))
        assertEquals("lo atendió el doctor pérez ayer.", say("Lo atendió el Dr. Pérez ayer."))
    }

    @Test
    fun siglas() {
        assertEquals("vivo en caba.", say("Vivo en C.A.B.A."))
        assertEquals("vivo en caba desde hace años", say("Vivo en C.A.B.A desde hace años"))
        assertEquals("lo investigó el efe be i ayer", say("Lo investigó el F.B.I. ayer"))
        assertEquals("la onu votó", say("La O.N.U. votó"))
        assertEquals("trajo el de ene i", say("Trajo el DNI"))
        assertEquals("una prueba de a de ene", say("Una prueba de ADN"))
        // Pronunciables, nombres con iniciales y romanos quedan como están.
        assertEquals("estudia en la uba", say("Estudia en la UBA"))
        assertEquals("la nasa lo confirmó", say("La NASA lo confirmó"))
        assertEquals("j. r. r. tolkien", say("J. R. R. Tolkien"))
        assertEquals("siglo diecinueve", say("Siglo XIX"))
        assertEquals("estados unidos.", say("EE. UU."))
    }

    @Test
    fun direccionesWebYCorreos() {
        assertEquals("entrá a doble ve doble ve doble ve punto googe punto com", say("Entrá a www.googe.com"))
        assertEquals("entrá a doble ve doble ve doble ve punto googe punto com.", say("Entrá a www.googe.com."))
        assertEquals("ver ejemplo punto com punto a erre barra libros barra dos mil veinticuatro", say("Ver https://ejemplo.com.ar/libros/2024"))
        assertEquals("escribí a juan punto perez arroba correo punto com", say("Escribí a juan.perez@correo.com"))
        assertEquals("está en mi guion sitio punto org, entrá", say("Está en mi-sitio.org, entrá"))
        // Sin "www." ni dominio conocido no es una dirección.
        assertEquals("fin.luego", say("fin.Luego"))
    }

    @Test
    fun cardinales() {
        val c = { v: Long -> SpanishNumbers.cardinal(v) }
        assertEquals("cero", c(0)); assertEquals("quince", c(15)); assertEquals("dieciséis", c(16)); assertEquals("veintiuno", c(21))
        assertEquals("veintidós", c(22)); assertEquals("treinta y uno", c(31)); assertEquals("cien", c(100)); assertEquals("ciento uno", c(101))
        assertEquals("quinientos", c(500)); assertEquals("setecientos setenta y siete", c(777)); assertEquals("mil", c(1000))
        assertEquals("dos mil veinticuatro", c(2024)); assertEquals("veintiún mil", c(21_000)); assertEquals("ciento un mil", c(101_000))
        assertEquals("un millón", c(1_000_000)); assertEquals("dos millones", c(2_000_000)); assertEquals("veintiún millones", c(21_000_000))
        assertEquals("mil millones", c(1_000_000_000)); assertEquals("un billón", c(1_000_000_000_000))
        assertEquals("doscientas", SpanishNumbers.cardinal(200, Gender.FEMININE))
        assertEquals("veintiuna", SpanishNumbers.cardinal(21, Gender.FEMININE))
        assertEquals("doscientas mil", SpanishNumbers.cardinal(200_000, Gender.FEMININE))
    }

    @Test
    fun concordanciaConElSustantivo() {
        assertEquals("tengo un libro y una casa", say("Tengo 1 libro y 1 casa"))
        assertEquals("veintiún días", say("21 días"))
        assertEquals("doscientas personas", say("200 personas"))
        assertEquals("veintiuna veces", say("21 veces"))
        assertEquals("uno de ellos", say("1 de ellos"))
    }

    @Test
    fun ordinales() {
        assertEquals("primero", say("1.º")); assertEquals("segunda", say("2.ª")); assertEquals("tercer piso", say("3.er piso"))
        assertEquals("primera", say("1ra")); assertEquals("segundo", say("2do")); assertEquals("cuarto", say("4to"))
        assertEquals("decimotercero", say("13º")); assertEquals("vigésimo primero", say("21.º")); assertEquals("decimoctava", say("18.ª"))
        assertEquals("centésimo", say("100.º"))
    }

    @Test
    fun negativosDecimalesYGrandes() {
        assertEquals("menos cinco grados celsius", say("-5 °C"))
        assertEquals("menos tres coma cinco", say("−3,5"))
        assertEquals("tres coma cero cinco", say("3,05"))
        assertEquals("cero coma cinco", say("0,5"))
        assertEquals("tres punto catorce", say("3.14"))
        assertEquals("dos millones trescientos mil", say("2.300.000"))
        assertEquals("diez mil", say("10\u202F000"))
    }

    @Test
    fun separadoresSegunLaConfiguracion() {
        val dot = SpeechNormalizer(NormalizerOptions(decimalStyle = DecimalStyle.DOT))
        assertEquals("un millón quinientos mil", say("1,500,000", dot))
        assertEquals("tres punto catorce", say("3.14", dot))
        assertEquals("mil quinientos", say("1,500", dot))
        val comma = SpeechNormalizer(NormalizerOptions(decimalStyle = DecimalStyle.COMMA))
        assertEquals("mil quinientos", say("1.500", comma))
        assertEquals("uno coma cinco", say("1,5", comma))
        // Automático: varios grupos con coma son miles; uno solo con coma es decimal (convención hispana).
        assertEquals("un millón quinientos mil", say("1,500,000"))
        assertEquals("uno coma quinientos", say("1,500"))
    }

    @Test
    fun fechasYHoras() {
        assertEquals("primero de enero de dos mil", say("01/01/2000"))
        assertEquals("uno de enero de dos mil", say("1/1/2000", SpeechNormalizer(NormalizerOptions(firstOfMonthOrdinal = false))))
        assertEquals("veinticinco de mayo de mil ochocientos diez", say("1810-05-25"))
        // Solo vale como mes/día: única lectura posible.
        assertEquals("veinticinco de mayo de mil ochocientos diez", say("05/25/1810"))
        // Fecha imposible: no se inventa.
        assertFalse(say("31/02/2020").contains("febrero"))
        assertEquals("a las catorce y treinta", say("a las 14:30"))
        assertEquals("las tres y cuarto".replace("cuarto", "quince"), say("las 3:15"))
        assertEquals("veinte horas", say("20:00 h"))
        assertEquals("ocho y cinco de la mañana", say("8:05 a. m."))
        assertEquals("una hora, veinte minutos y cinco segundos", say("1:20:05"))
        // Sin indicios de hora ("Juan 3:16") se leen dos números.
        assertEquals("juan tres dieciséis", say("Juan 3:16"))
    }

    @Test
    fun monedasSinAsignarLoAmbiguo() {
        assertEquals("tres euros con noventa y nueve", say("3,99 €"))
        assertEquals("un euro", say("1 €"))
        assertEquals("un millón de euros", say("1.000.000 €"))
        assertEquals("cien dólares", say("US$100"))
        assertEquals("una libra", say("£1"))
        // "$" es ambiguo: solo el número, salvo que el usuario elija la moneda.
        assertEquals("doce con cincuenta", say("$12,50"))
        assertEquals("cien pesos", say("$100", SpeechNormalizer(NormalizerOptions(dollar = DollarReading.PESOS))))
        assertEquals("cinco millones de dólares", say("$5 millones", SpeechNormalizer(NormalizerOptions(dollar = DollarReading.DOLLARS))))
    }

    @Test
    fun porcentajesUnidadesYFracciones() {
        assertEquals("tres coma cinco por ciento", say("3,5 %"))
        assertEquals("un kilómetro", say("1 km"))
        assertEquals("veintiún kilómetros", say("21 km"))
        assertEquals("una hora", say("1 h"))
        assertEquals("uno coma cinco litros", say("1,5 l"))
        assertEquals("veinticinco grados celsius", say("25 °C"))
        assertEquals("ocho gigabytes", say("8GB"))
        assertEquals("un medio", say("1/2")); assertEquals("tres cuartos", say("3/4")); assertEquals("dos tercios", say("2/3"))
        assertEquals("un medio", say("½")); assertEquals("dos y medio", say("2 ½"))
        // Denominador sin nombre: no se inventa que es una fracción.
        assertEquals("veinticuatro barra siete", say("24/7"))
    }

    @Test
    fun romanosSoloConContexto() {
        assertEquals("siglos quince y dieciséis", say("siglos XV y XVI"))
        assertEquals("siglo veintiuno", say("s. XXI"))
        assertEquals("capítulo cuatro", say("Capítulo IV"))
        assertEquals("luis catorce", say("Luis XIV"))
        assertEquals("isabel segunda", say("Isabel II"))
        assertEquals("juan pablo segundo", say("Juan Pablo II"))
        // Sin contexto no se toca: "MIX", "CD", "Washington DC", una "I" suelta, "Vitamina C".
        assertEquals("el cd y el mix", say("el CD y el MIX"))
        assertEquals("washington dc", say("Washington DC"))
        assertEquals("vitamina c", say("Vitamina C"))
    }

    @Test
    fun telefonosCodigosYRangos() {
        assertEquals("más cincuenta y cuatro, uno uno, cuatro cinco seis siete, ocho nueve cero uno", say("+54 11 4567-8901"))
        assertEquals("teléfono cuatro cinco seis siete, ocho nueve cero uno", say("Tel. 4567-8901"))
        assertEquals("covid diecinueve", say("COVID-19"))
        assertEquals("mp tres y cuatro g", say("MP3 y 4G"))
        assertEquals("agente cero cero siete", say("agente 007"))
        assertEquals("cuatro cinco seis siete ocho nueve cero uno dos tres", say("4567890123"))
        assertEquals("mil novecientos noventa a dos mil", say("1990-2000"))
        assertEquals("páginas diez a quince", say("pp. 10-15"))
        assertEquals("diez a veinte kilómetros", say("10-20 km"))
    }

    @Test
    fun abreviaturas() {
        assertEquals("la señora gómez y el señor ruiz", say("La Sra. Gómez y el Sr. Ruiz"))
        assertEquals("viajó a estados unidos en mil novecientos noventa", say("viajó a EE. UU. en 1990"))
        assertEquals("estados unidos.", say("EE. UU."))
        assertEquals("y otros, etcétera.", say("y otros, etc."))
        assertEquals("página doce", say("pág. 12"))
        assertEquals("en el año cuarenta y cuatro antes de cristo.", say("en el año 44 a. C."))
        // "cap" dentro de una palabra no se toca.
        assertEquals("capacidad", say("capacidad"))
    }

    @Test
    fun reglasDesactivables() {
        val noRoman = SpeechNormalizer(NormalizerOptions(enabled = NormRule.entries.toSet() - NormRule.ROMAN))
        assertEquals("felipe ii", say("Felipe II", noRoman))
        val noAbbr = SpeechNormalizer(NormalizerOptions(enabled = NormRule.entries.toSet() - NormRule.ABBREVIATIONS))
        assertEquals("dr. pérez", say("Dr. Pérez", noAbbr))
        val none = SpeechNormalizer(NormalizerOptions(enabled = emptySet()))
        val text = "El 25/05/1810, a las 14:30, el Dr. Pérez pagó 3,99 € (25%)."
        assertEquals(text, none.normalize(text).text)
        assertTrue(NormalizerOptions().fingerprint != noRoman.options.fingerprint)
    }

    @Test
    fun conservaElOriginalYElMapaDePosiciones() {
        val original = "El Dr. Pérez nació en 1810 y vivió 25 años."
        val r = n.normalize(original)
        assertEquals(original, r.original)
        assertTrue(r.changed)
        // Cada tramo reemplazado apunta al texto original exacto.
        val rep = r.replacements.first { original.substring(it.origStart, it.origEnd) == "1810" }
        assertEquals("mil ochocientos diez", r.text.substring(rep.normStart, rep.normEnd))
        assertEquals(original.indexOf("1810"), r.originalOffset(rep.normStart + 3))
        // Lo que no cambió conserva su posición relativa.
        val vivio = r.text.indexOf("vivió")
        assertEquals(original.indexOf("vivió"), r.originalOffset(vivio))
        // Texto sin nada que normalizar: idéntico y sin tramos.
        val plain = n.normalize("La tarde caía sobre la ciudad.")
        assertFalse(plain.changed)
        assertEquals("La tarde caía sobre la ciudad.", plain.text)
    }

    @Test
    fun textoDeNovelaNoSeEstropea() {
        val t = "—¿Vamos? —preguntó Ana. Bueno, sí. Todavía faltan doce páginas, y no era la primera vez."
        assertEquals(t, n.normalize(t).text)
        val mixed = "El 3 de marzo de 1999, Juan compró 2 entradas por $1.500 para la sección II."
        assertEquals("el tres de marzo de mil novecientos noventa y nueve, juan compró dos entradas por mil quinientos para la sección dos.", say(mixed))
    }
}
