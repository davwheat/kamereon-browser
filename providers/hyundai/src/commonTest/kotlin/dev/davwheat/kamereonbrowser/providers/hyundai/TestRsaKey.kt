package dev.davwheat.kamereonbrowser.providers.hyundai

/** A 2048-bit RSA key made for these tests only. Its private half lets the tests decrypt what the app encrypts. */
internal object TestRsaKey {
    const val MODULUS_BASE64URL =
        "w_KYm5m-k2kdDe_8x_2DUxi-gH17UImdLz8crzZTILliG0qx1PqD1F0LuxRc1laUroBPpSgJUCITVE3pq_uLoMG-fH4ZQFyR9wVH" +
        "tufAj3F-Cl5g33O6n8o86TuF3JcfQz2fut5s4VwuU5MNj54RzyCQk-zT73s014ryr4AFJMCqYTaLZ5vvtSI3IJ7EbUUtqecK4xyY" +
        "90sXW5x1elLyBPV4Gfhn2JMJ6KGWnIoJk2kowQnm3PVMzrkskjPPvLArfDK308cC5FVo94-OY2yzQWISY92lU3SaIrZr7-ozv_D0" +
        "A8zF19TNFLyakYhGulC-Xq_bd54BxTi5SiKqivERJw"
    const val EXPONENT_BASE64URL = "AQAB"

    val modulus = base64("w/KYm5m+k2kdDe/8x/2DUxi+gH17UImdLz8crzZTILliG0qx1PqD1F0LuxRc1laUroBPpSgJUCITVE3pq/uLoMG+fH4ZQFyR9wVHtufAj3F+Cl5g33O6n8o86TuF3JcfQz2fut5s4VwuU5MNj54RzyCQk+zT73s014ryr4AFJMCqYTaLZ5vvtSI3IJ7EbUUtqecK4xyY90sXW5x1elLyBPV4Gfhn2JMJ6KGWnIoJk2kowQnm3PVMzrkskjPPvLArfDK308cC5FVo94+OY2yzQWISY92lU3SaIrZr7+ozv/D0A8zF19TNFLyakYhGulC+Xq/bd54BxTi5SiKqivERJw==")
    val privateExponent = base64(
        "UpJLbt6V6YaVAMeNzTTufzjhJkI6kdC71SoSS19oHlUgm4GZeLdskDP5eod1K7lmhDZ72YwKiKMjZBZFDv08dKzQOaPlvjKELAUk" +
        "mFYG1iusQnBNADzDewx9KIe1vCROv0YbpmKOnVT8DKneQBQLSy5c3okhMjzIIsBhzkTzZe2xg/S7qzSPPcLYXEmX++jom3D2SeNm" +
        "dnhImD1pDLwzzFWUlV8ylnqAy3ZNCm+NY6Kkb0j8BZdKIyRwI99vYZ3QQYXm/AMFoNG363ycTMAVymxW5ROcDxh0eO9I9fwgr7w1" +
        "shMRCNYN4km5UNQSX/XA5U/ZC5TXALhu7yEhvZuWgQ==",
    )
    val prime1 = base64("7drL4yXndA3SxNKxvmfDu/9rcl65qdY3M6MbAUC4fN3jkTwZcqjgLZRxdMU/BugHjWdoe5g6WzwBX5+Q89M3bC+0cpyGLXvUrL6D" +
        "Tej2jAS0VWu8KMTaeBaYlw1EyGHSD6gHTJVLT1oMfcQ1fYz1PkOhgu9Zo5Gbf3xN6+SC+uc=")
    val prime2 = base64("0uVfZeoRTiCX+vv0aw5ZkghG8ldpubpaj46DnHQ2iPwVQhlbN8OTnDFEsmdWgaS3UppBMnotGhiVwCJemq5UWLVb/upjpP6Jy0sc" +
        "B+JAEbCMUW/7lOlBKFjaW9b3MKeqxGAjvFrEYkKVrduTlo4ownnNtIn0iEV5BZB3H1gir8E=")
    val exponent1 = base64("PwbZPAmROUlobks+Wiv4y9o0yIudOwnOetpfj4ds23mYkaWRQLbLIIjTP5P8zYGybp/WKdn+rKpL2uDXciSn7Pz/HdeoHmlPw65/" +
        "8KconZWpi3EO3Oa81VF3gZ88eLSjCw8FUB/HYvGDmdfiLLCrU6JsK9vsrtEomTGBHF7i7kU=")
    val exponent2 = base64("sf4E1e8HS/kWTC35y6EA189EkaRVBvvREvgk/BbZMCQRjQf5hMb7/gdXA3tT93cdggnOnNug1TWKre5UChi392aZjjwkfUyW3400" +
        "yzKZAFURGGp62uNCqtrS8FAtsFLSPYsmngG9XXD1AxcfKSIyJHDIvGbyi1CXI6sZ3spz/AE=")
    val coefficient = base64("4DS45mUpXvAhvTIBv+BcRx0jDgaGbK3jTZKbLOMhkV1AVJvHE0vU58kq8s2EfbGo9v8s2rqITDBqeoxKhobs710hmTrAOcg97psk" +
        "u5hAT7VxE6kzfRzSu241sVAlU/FQz1hONAZxv4AUkjjFEY68Pp2oXcJR7mpZbSVK1kFCWig=")

    private fun base64(value: String) = kotlin.io.encoding.Base64.decode(value)
}
