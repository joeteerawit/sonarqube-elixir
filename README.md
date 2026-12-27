# sonar-elixir

> SonarQube plugin for static analysis of Elixir projects.

[![CI](https://github.com/hpopp/sonar-elixir/actions/workflows/ci.yml/badge.svg)](https://github.com/hpopp/sonar-elixir/actions/workflows/ci.yml)
[![Version](https://img.shields.io/badge/version-0.1.1-orange.svg)](https://github.com/hpopp/sonar-elixir/commits/main)
[![License](https://img.shields.io/github/license/hpopp/sonar-elixir)](LICENSE)
[![Last Updated](https://img.shields.io/github/last-commit/hpopp/sonar-elixir.svg)](https://github.com/hpopp/sonar-elixir/commits/main)

> [!NOTE]
> This plugin is in early development. Only a subset of rules are currently implemented.
> Feedback, bug reports, and contributions are welcome.

## Features

- **Static analysis** -- Rules covering security vulnerabilities, reliability bugs, and code smells.
- **No Elixir needed** -- The scanner parses Elixir itself, so it also works in the official `sonar-scanner-cli` image.
- **Metrics** -- Lines of code, comment lines, functions, cyclomatic and cognitive complexity, and duplications.
- **Test coverage** -- Imports coverage via the [`sonarqube`](https://github.com/hpopp/mix-sonarqube) Hex package.
- **Syntax highlighting** -- Elixir-aware highlighting in the SonarQube code viewer.

## Installation

**Compatibility:** SonarQube 2025.1 LTA and later (Community Build and Server editions).

1. Download the latest `sonar-elixir-plugin-x.y.z.jar` from [Releases](https://github.com/hpopp/sonar-elixir/releases).

2. Copy the JAR to your SonarQube installation's plugin directory.

```shell
cp sonar-elixir-plugin-0.1.0.jar $SONARQUBE_HOME/extensions/plugins/
```

3. Restart SonarQube.

**Docker users** can volume-mount the JAR instead. See the included `docker-compose.yml` for an example.

> **Note:** The machine that runs `sonar-scanner` does not need Elixir. The parser supports the syntax of Elixir 1.20.

## Project Setup

Create a `sonar-project.properties` file in your project root:

```properties
sonar.projectKey=my-elixir-app
sonar.projectName=My Elixir App
sonar.sources=lib
sonar.tests=test
sonar.sourceEncoding=UTF-8
sonar.host.url=http://localhost:9000

# Include if using mix-sonarqube for coverage reporting.
sonar.coverageReportPaths=cover/sonar-coverage.xml
```

Then run the scanner:

```shell
sonar-scanner
```

### Properties

| Property                     | Description                          | Default    |
| ---------------------------- | ------------------------------------ | ---------- |
| `sonar.elixir.file.suffixes` | File extensions recognized as Elixir | `.ex,.exs` |
| `sonar.coverageReportPaths`  | Path to the generated coverage XML   | _(none)_   |

## Coverage

Coverage is handled by the [`sonarqube`](https://github.com/hpopp/mix-sonarqube) Hex package. See its README for installation and setup instructions.

## Credo and Sobelow

SonarQube imports SARIF reports without a plugin, and both tools can write one:

```shell
mix credo --format sarif > credo.sarif
mix sobelow --format sarif > sobelow.sarif
```

```properties
sonar.sarifReportPaths=credo.sarif,sobelow.sarif
```

Run them from the project root, so that the paths in the reports match. Their issues are shown as external issues.

## CI Integration

A typical CI pipeline needs Elixir (for tests and coverage) and `sonar-scanner` (Java-based). The full sequence:

```yaml
# Example GitHub Actions steps
- name: Install dependencies
  run: mix deps.get

- name: Run tests with coverage
  run: mix sonarqube.coverage

- name: Run SonarQube scanner
  run: sonar-scanner
  env:
    SONAR_TOKEN: ${{ secrets.SONAR_TOKEN }}
    SONAR_HOST_URL: ${{ secrets.SONAR_HOST_URL }}
```

## Rules

### Vulnerabilities

| Key                         | Description                                                | Severity | Default |
| --------------------------- | ---------------------------------------------------------- | -------- | :-----: |
| `code_evaluation`           | Code should not be built and evaluated at run time         | Major    |    ✓    |
| `command_injection`         | Shell commands should not be built from values             | Critical |    ✓    |
| `dynamic_atom`              | Atoms should not be created from request data              | Critical |    ✓    |
| `hardcoded_secret`          | Credentials should not be hardcoded                        | Blocker  |    ✓    |
| `missing_csrf_protection`   | Routers with sessions should check CSRF tokens             | Critical |    ✓    |
| `open_redirect`             | Redirects should not follow URLs from the request          | Major    |    ✓    |
| `path_traversal`            | File paths should not be built from request data           | Critical |    ✓    |
| `sensitive_data_in_logs`    | Secrets should not be written to the logs                  | Major    |    ✓    |
| `sql_injection`             | SQL queries should use parameters, not interpolated values | Major    |    ✓    |
| `tls_verification_disabled` | TLS certificates should be verified                        | Critical |    ✓    |
| `unescaped_html`            | Values should not skip HTML escaping                       | Major    |    ✓    |
| `unsafe_deserialization`    | Erlang terms should be decoded with the :safe option       | Major    |    ✓    |
| `weak_hash`                 | MD5 and SHA-1 should not protect secrets                   | Critical |    ✓    |

### Bugs

| Key                  | Description                                                     | Severity | Default |
| -------------------- | --------------------------------------------------------------- | -------- | :-----: |
| `compile_time_env`   | Environment variables should not be read into module attributes | Major    |    ✓    |
| `identical_branches` | Branches of a conditional should not all be identical           | Major    |    ✓    |
| `identical_operands` | Both sides of an operator should not be identical               | Major    |    ✓    |
| `raise_in_rescue`    | Rescued exceptions should be raised again with reraise          | Minor    |    ✓    |
| `unused_result`      | Results of functions without side effects should be used        | Major    |    ✓    |

### Code Smells

| Key                      | Description                                              | Severity | Default |
| ------------------------ | -------------------------------------------------------- | -------- | :-----: |
| `append_in_loop`         | Lists should not be built by appending in a loop         | Major    |    ✓    |
| `cognitive_complexity`   | Cognitive complexity of functions should not be too high | Critical |    ✓    |
| `debug_statement`        | Breakpoints and dbg calls should be removed              | Major    |    ✓    |
| `expensive_empty_check`  | Lists should not be counted to check if they are empty   | Minor    |    ✓    |
| `function_names`         | Function names should be written in snake_case           | Minor    |    ✓    |
| `io_inspect`             | `IO.inspect` calls should be removed                     | Major    |    ✓    |
| `large_module`           | Modules should not have too many lines                   | Minor    |         |
| `missing_moduledoc`      | Modules should have a `@moduledoc` attribute             | Minor    |    ✓    |
| `module_attribute_names` | Module attribute names should be written in snake_case   | Minor    |    ✓    |
| `module_names`           | Module names should be written in PascalCase             | Minor    |    ✓    |
| `pipe_chain_start`       | Pipe chains should start with a raw value                | Minor    |         |
| `query_in_loop`          | Database queries should not run once per element         | Major    |    ✓    |
| `too_many_parameters`    | Functions should not have too many parameters            | Major    |    ✓    |

Rules marked with ✓ in **Default** are active in the built-in "Elixir Way" quality profile. All rules can be individually enabled or disabled in SonarQube's quality profile settings.

[docs/rules.md](docs/rules.md) explains how rules are chosen, and what is left to Credo, Sobelow and the compiler.

Add `# NOSONAR` to a line to hide its issues.

## Contributing

### Prerequisites

- Java 17+
- Maven

### Build

```shell
mvn package
```

The plugin JAR is written to `target/sonar-elixir-plugin-x.y.z.jar`.

### Test

```shell
mvn test
```

### Local SonarQube

The included `docker-compose.yml` runs a SonarQube instance with the plugin mounted:

```shell
docker compose up
```

SonarQube will be available at `http://localhost:9000` (default credentials: `admin` / `admin`).

## License

Copyright (c) 2026 Henry Popp

This project is MIT licensed. See the [LICENSE](LICENSE) for details.
