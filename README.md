# FHIR StructureDefinition → FSH Implementation Guide Generator

A Java 21 / Spring Boot service that converts a **FHIR R4 `StructureDefinition` XML profile**
into a complete **FHIR Shorthand (FSH)** Implementation Guide project, ready to compile with
[SUSHI](https://fshschool.org/) and publish with the HL7 FHIR IG Publisher.

## Features

- Parses `StructureDefinition` XML with **HAPI FHIR** (FHIR R4).
- Generates FSH **profiles**, preserving:
  - cardinalities (`* path min..max`)
  - must-support flags (`MS`)
  - value-set bindings with strength (`* path from VS (required|extensible|preferred|example)`)
  - type / reference narrowing (`only`, `Reference(Target)`)
  - fixed / pattern values (`* path = value`)
  - extension slicing (`* extension contains ...`)
  - slicing discriminators (`^slicing.*`)
  - invariants (`Invariant:` + `* path obeys key`)
- Generates **extensions** (from Extension StructureDefinitions, or self-contained stubs for
  IG-owned extensions referenced by URL).
- Generates **ValueSet** and **CodeSystem** placeholders for IG-owned bindings.
- Generates **example instances** (`Instance: ... InstanceOf: ...`).
- Generates **`sushi-config.yaml`** and **IG Publisher** support files (`ig.ini`,
  `ignoreWarnings.txt`, `index.md`, run scripts).
- Produces a **downloadable ZIP** mirroring the IG project layout.

## Tech stack

- Java 21, Spring Boot 3.3, Maven
- HAPI FHIR 7.4 (R4)
- Jackson XML / YAML

## Run

```bash
mvn spring-boot:run
```

## API

| Method | Path                     | Body                         | Response          |
|--------|--------------------------|------------------------------|-------------------|
| POST   | `/api/convert/preview`   | StructureDefinition XML      | JSON list of files|
| POST   | `/api/convert/download`  | StructureDefinition XML      | `application/zip` |
| POST   | `/api/convert/upload`    | multipart `file`             | `application/zip` |

Example:

```bash
curl -X POST http://localhost:8080/api/convert/download \
  -H "Content-Type: application/xml" \
  --data-binary @src/main/resources/samples/StructureDefinition-UKCore-Condition.xml \
  -o fsh-ig-project.zip
```

## Generated project layout

```
sushi-config.yaml
ig.ini
README.md
input/
  fsh/
    profiles/      *.fsh
    extensions/    *.fsh
    valuesets/     *.fsh
    codesystems/   *.fsh
    examples/      *.fsh
  pagecontent/index.md
  ignoreWarnings.txt
  source/<name>-StructureDefinition.xml
_genonce.sh / _genonce.bat / _updatePublisher.sh
```

## Build & test

```bash
mvn clean test
```

A sample `StructureDefinition-UKCore-Condition.xml` is included under
`src/main/resources/samples/`.
