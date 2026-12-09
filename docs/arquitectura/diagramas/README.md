# Diagramas del DAS V4.0

Fuentes PlantUML de las figuras del [DAS V4.0](../DAS_Patent_Sweep_V4.0.pdf). Todas incluyen `estilo.iuml`, que fija
la fuente, los colores y la resolución (200 dpi), así que se generan desde esta carpeta.

| Archivo | Figura del DAS |
|---|---|
| `f1_contexto.puml` | 1. Contexto de integración en la plataforma SOA de Cutit Saws |
| `f2_componentes.puml` | 2. Vista física: diagrama de componentes |
| `f3_er.puml` | 3. Diagrama entidad-relación de la base de datos |
| `f4_seq_barrido.puml` | 4. Secuencia del barrido periódico y del aviso a Materiales (HU-01, HU-12) |
| `f5_seq_evaluacion.puml` | 5. Secuencia de la evaluación de una fórmula (HU-03) |
| `f6_despliegue.puml` | 6. Diagrama de despliegue |

## Regenerar los PNG

Necesita Java y el JAR de [PlantUML](https://plantuml.com/download); los diagramas que no son de secuencia
(contexto, componentes, ER y despliegue) también necesitan Graphviz (`dot`):

```bash
cd docs/arquitectura/diagramas
java -jar plantuml.jar -tpng *.puml
```

Los diagramas grandes (el ER y el de componentes) superan el tamaño máximo por defecto de 4096 px y salen
recortados. En ese caso, suba el límite:

```bash
java -DPLANTUML_LIMIT_SIZE=8192 -jar plantuml.jar -tpng *.puml
```

Los PNG generados no se versionan: si cambia un diagrama, actualice la fuente aquí y la figura en el DOCX del DAS.
