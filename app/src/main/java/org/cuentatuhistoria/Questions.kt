package org.cuentatuhistoria

/** IDs are explicit and immutable. Never renumber existing entries. */
data class Question(val id: Int, val text: String)
object Questions {
    val all: List<Question> = """
1|¿Cuál es el primer recuerdo que tienes de tu vida?
2|¿Qué te contaron sobre el día en que naciste?
3|Si volvieras a la casa donde creciste, ¿qué rincón querrías ver primero?
4|¿Qué sonido te hace pensar en esa casa?
5|¿Qué olor te recuerda a tu infancia?
6|¿A qué jugabas cuando salías a la calle?
7|¿Tenías algún apodo? ¿Quién te lo puso?
8|¿Qué travesura de tu infancia todavía te da risa?
9|¿A quién buscabas cuando tenías miedo?
10|¿Qué era para ti un día perfecto cuando tenías ocho o nueve años?
11|¿Qué historia retrata bien a una persona que te cuidó de pequeño?
12|¿Qué escena de tu infancia recuerdas con más cariño?
13|¿Qué hacía tu familia cuando se reunía un domingo?
14|¿Con quién te gustaba sentarte a conversar y de qué hablaban?
15|¿Qué anécdota recuerdas de las personas con las que creciste?
16|¿Qué te enseñó una persona mayor con su ejemplo?
17|¿Quién de la familia tenía una forma de ser que nadie olvida?
18|¿Qué frase repetían tanto en tu casa que todavía la dices?
19|¿Qué sabes de cómo se conocieron dos personas importantes en tu infancia?
20|¿Qué historia sobre generaciones anteriores te gustaría conservar?
21|¿Cómo era el camino de tu casa a la escuela?
22|¿Qué maestro recuerdas y qué hizo para que no lo olvidaras?
23|¿Quién fue tu primer gran amigo y cómo se conocieron?
24|¿Qué te gustaba aprender aunque nadie te lo pidiera?
25|¿Qué anécdota de la escuela todavía contarían tus compañeros?
26|¿Qué hacías al salir de clases?
27|¿Cómo fue la primera vez que tuviste una responsabilidad importante en casa?
28|¿Cómo ganaste o conseguiste tu primer dinero? ¿En qué lo usaste?
29|¿Qué soñabas con ser de grande?
30|¿Qué se te daba bien en aquella época que hoy casi nadie sabe?
31|¿Cómo describirías el pueblo, la ciudad o el barrio donde creciste?
32|Si hoy volvieras a tu barrio, ¿qué lugar visitarías primero?
33|¿Qué paisaje del lugar donde creciste recuerdas mejor?
34|¿Qué música sonaba en tu casa o en tu barrio?
35|¿Cómo era un día de fiesta en el lugar donde vivías?
36|¿Qué comida te transporta a esa época y quién la preparaba?
37|¿Cómo se ayudaban los vecinos cuando alguien necesitaba algo?
38|¿Cuál fue la primera noticia importante que recuerdas? ¿Dónde estabas cuando la escuchaste?
39|¿Qué cambio en tu comunidad se notó más en tu vida cotidiana?
40|¿Qué costumbre de tu infancia te gustaría que se conservara?
41|¿Cómo era un sábado cualquiera cuando tenías veinte años?
42|¿Dónde se reunían tus amigos y qué hacían para divertirse?
43|¿Qué canción te recuerda una etapa de tu juventud? ¿Qué estaba pasando en tu vida?
44|¿Cómo fue la primera vez que viajaste sin tu familia?
45|¿Qué recuerdo tienes de tu primer amor?
46|¿Cuándo sentiste por primera vez que ya eras una persona adulta?
47|¿Qué decisión tomaste por tu cuenta aunque los demás no estuvieran de acuerdo?
48|¿Qué imaginabas que estarías haciendo a los cuarenta años?
49|¿Qué aventura de tu juventud todavía te hace sonreír?
50|Si pudieras pasar una tarde con tus amigos de aquella época, ¿qué harían?
51|¿Cuál fue tu primer trabajo y qué pasó el primer día?
52|¿Quién te enseñó un oficio o una habilidad que sigues usando?
53|¿Qué trabajo hecho con tus propias manos te dio más satisfacción?
54|¿Qué aprendiste trabajando con una persona muy distinta a ti?
55|¿Cuál fue el mejor consejo de trabajo que alguien te dio?
56|¿Qué hiciste con el primer sueldo que recuerdas haber cobrado?
57|¿Para qué compra importante tuviste que ahorrar, y cómo lo lograste?
58|¿Qué hacías para que el dinero alcanzara en una época difícil?
59|¿Qué parte de tu trabajo sorprendería a quienes te conocen?
60|¿Qué oficio o habilidad te gustaría enseñar a otra persona?
61|¿Cómo conociste a una persona que llegó a ser muy importante para ti?
62|¿Qué pequeño gesto de alguien te hizo sentir cariño?
63|¿Qué amistad te acompañó en una etapa que no habrías podido llevar igual sin esa persona?
64|¿Cómo era la primera casa que sentiste como tuya?
65|¿Qué recuerdas de la llegada de alguien nuevo a tu vida?
66|¿Qué has aprendido al cuidar a otra persona?
67|¿Qué actividad que compartías con alguien te gustaría repetir?
68|¿Qué tradición empezaste con las personas cercanas a ti?
69|¿Cómo viviste la llegada de una nueva generación a tu entorno?
70|¿Qué momento compartido te gustaría que otra persona pudiera volver a ver?
71|¿Qué decisión cambió tu vida más de lo que esperabas?
72|¿Qué mudanza recuerdas más y qué dejaste atrás?
73|¿Cuándo te tocó empezar de nuevo? ¿Cuál fue el primer paso?
74|¿En qué momento alguien apareció para ayudarte cuando más lo necesitabas?
75|¿Qué error te enseñó algo que después te sirvió?
76|¿Qué recuerdo bonito conservas de alguien a quien echas de menos?
77|¿Cuándo hiciste algo importante a pesar de tener miedo?
78|¿Qué época difícil ayuda a entender quién eres hoy?
79|¿Qué avance o invento cambió más tu forma de vivir?
80|¿Qué decisión difícil volverías a tomar igual, sabiendo lo que sabes hoy?
81|Elige una foto de tu infancia. ¿Quién sale y qué estaba pasando ese día?
82|Elige una foto en la que aparezcas con alguien. ¿Qué pasó fuera de la foto?
83|¿Qué objeto guardas desde hace años? Si lo tienes a mano, muestra algún detalle y cuenta su historia.
84|¿Hay una carta, postal o dedicatoria cuya historia quieras contar?
85|¿A quién te gustaría presentar a través de una foto antigua?
86|¿Cómo prepararías una receta que recuerdas con cariño? ¿Cómo sabes que está lista?
87|¿Qué canción escuchabas en la infancia? Si quieres, canta un pedacito.
88|¿Qué ropa llevaste en un día especial? Si tienes una foto, puedes mostrarla.
89|¿Cómo se hacía antes una tarea que hoy se resuelve con el teléfono?
90|Si tuvieras que escoger tres fotos para contar tu vida, ¿cuáles serían y qué historia cuenta cada una?
91|¿Qué recuerdo conservas de una persona que te conocía muy bien?
92|¿Qué aprendiste al hacer algo por primera vez con otra persona?
93|¿Qué preparativos recuerdas de una celebración importante?
94|¿Qué día corriente acabó convirtiéndose en un recuerdo especial?
95|¿Qué ocurrencia de alguien cercano todavía te da risa?
96|¿Qué experiencia compartida te acercó más a otra persona?
97|¿Qué gesto tuyo reconoces también en otra persona?
98|¿Qué historia compartida has oído contar de dos maneras distintas? ¿Cómo la recuerdas tú?
99|¿Qué anécdota te gustaría que alguien contara dentro de muchos años?
100|Si pudieras reunir a tus seres queridos por un día, ¿dónde sería y qué harían?
101|¿Qué aprendiste tarde que te habría gustado saber antes?
102|¿Qué te enseñó la vida sobre cómo tratar a la gente?
103|¿Qué consejo de tus padres no entendías de joven y ahora sí?
104|¿Qué significa para ti tener una buena vida? ¿Cuándo has sentido que la tenías?
105|¿Qué cosa pequeña haces que casi siempre te alegra el día?
106|¿En qué tema cambiaste de opinión con los años? ¿Qué te hizo cambiar?
107|¿Qué ejemplo te dejó alguien que nunca se propuso darte una lección?
108|¿Qué consejo sobre el dinero te habría servido cuando empezabas a trabajar?
109|¿Qué aprendiste sobre mantener unida a una familia cuando cada quien vive lejos?
110|¿Qué le dirías hoy a la persona que eras a los veinte años?
111|¿Qué te gustaría que una generación futura supiera de ti?
112|¿Qué te enorgullece de las personas con las que has compartido tu vida?
113|¿Qué te gustaría hacer más a menudo con alguien cercano?
114|¿Qué tradición te gustaría que siguiera viva dentro de veinte años?
115|¿Qué sueño todavía tienes ganas de cumplir?
116|¿Qué lugar recomendarías visitar para entender tus raíces?
117|¿Qué palabras ofrecerías a alguien que esté pasando por un momento difícil?
118|¿Qué te gustaría decirle a alguien de la familia que quizás nunca te escuchó decirlo?
119|¿Qué parte de tu vida te gustaría contar que aún no ha salido en estas preguntas?
120|Si alguien ve este video dentro de muchos años, ¿qué te gustaría decirle directamente?
""".trimIndent().lines().map { val (id, text) = it.split('|', limit = 2); Question(id.toInt(), text) }
    fun get(id: Int) = all.single { it.id == id }
}
