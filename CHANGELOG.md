# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- 23 rules for security, reliability and maintainability. See [docs/rules.md](docs/rules.md).
- Metrics for functions, modules, cyclomatic and cognitive complexity.
- Duplicated code detection.
- Support for `# NOSONAR`.
- Clean Code attributes, software quality impacts and CWE numbers for all rules.
- Files that cannot be parsed are reported to SonarQube as analysis errors, with a total in the log.

### Changed

- Elixir files are parsed inside the plugin. The scanner no longer needs an `elixir` binary.
- Most rules skip test files. Size metrics are saved for source files only.

### Fixed

- `hardcoded_secret` reported atoms such as `field :password, :string`, had no line for known prefixes, and reported placeholders.
- `function_names` reported operators, sigils and every clause of the same function.
- `module_attribute_names` reported each use of an attribute instead of its definition.
- `missing_moduledoc` reported exceptions, scripts, generated files and the modules that Phoenix generates.
- `pipe_chain_start` reported field access such as `user.name |> f()`.
- `io_inspect` reported calls that write to a device.

## [0.1.1] - 2026-03-08

### Fixed

- Relax Plugin API for SonarQube 2025.1 LTA compatibility. [#2](https://github.com/hpopp/sonar-elixir/pull/2)

## [0.1.0] - 2026-03-08

Initial release.
