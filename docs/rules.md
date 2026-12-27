# Rule catalogue

Target: Elixir 1.20 on OTP 27 to 29. The parser also reads the source of 1.21.0-rc.0.

## Principle

1. **Few rules that are right.** A rule goes in when most findings on real projects make a developer change the code. Above about 10 % false positives it is narrowed or dropped.
2. **Do not repeat other tools.** The compiler, the formatter and Credo run on the developer's machine. This plugin covers what a reviewer or an attacker finds later.
3. **Names and types decide, not guesses.** `:password` is an atom, `"hunter2"` is a string. Security rules look at where a value comes from.
4. **Code that runs in production comes first.** Test files, scripts, Mix tasks and development config are left out where a finding there means nothing.

Rule keys never change, because issues and quality profiles refer to them.

## Rules

Ranked by value inside each group. "Request data" means a variable `params`, a value matched from a map with string keys in the function head, or a request field of `conn`, followed inside one function.

### Security

| Key                         | Detects                                                           | Severity | CWE | Source                    |
| --------------------------- | ----------------------------------------------------------------- | -------- | --- | ------------------------- |
| `hardcoded_secret`          | A string in a key or attribute with a secret name, known prefixes | Blocker  | 798 | sonar-python S2068        |
| `command_injection`         | A shell command built from values                                 | Critical | 78  | EEF, Sobelow CI           |
| `sql_injection`             | A value inside SQL text, in a place where a parameter can go      | Major    | 89  | Sobelow SQL               |
| `dynamic_atom`              | An atom made from request data                                    | Critical | 400 | EEF, Elixir anti-patterns |
| `unsafe_deserialization`    | `binary_to_term` without `:safe`                                  | Major    | 502 | EEF, Sobelow BinToTerm    |
| `path_traversal`            | A file path made from request data                                | Critical | 22  | Sobelow Traversal         |
| `tls_verification_disabled` | `verify: :verify_none`                                            | Critical | 295 | EEF, sonar-python S4830   |
| `unescaped_html`            | `raw/1` on a field of a record or map, also inside `~H`           | Major    | 79  | Sobelow XSS               |
| `open_redirect`             | `redirect(external: ...)` with request data                       | Major    | 601 | Phoenix docs              |
| `code_evaluation`           | `Code.eval_string` and `Code.compile_string` on a value           | Major    | 95  | EEF, Sobelow RCE          |
| `missing_csrf_protection`   | A router with `:fetch_session` and no `:protect_from_forgery`     | Critical | 352 | Sobelow Config.CSRF       |
| `sensitive_data_in_logs`    | A log call that prints a password, key or token                   | Major    | 532 | EEF                       |
| `weak_hash`                 | MD5 or SHA-1 on a value with a secret name                        | Critical | 327 | sonar-python S4790        |

### Reliability

| Key                  | Detects                                                     | Severity | Source              |
| -------------------- | ----------------------------------------------------------- | -------- | ------------------- |
| `compile_time_env`   | `System.get_env` in a module attribute, fixed at build time | Major    | Phoenix docs        |
| `unused_result`      | `Map.put(map, :a, 1)` and similar as a statement of its own | Major    | Credo UnusedEnum... |
| `identical_operands` | The same value on both sides of an operator                 | Major    | Sonar S1764         |
| `identical_branches` | A conditional where all branches do the same                | Major    | Sonar S3923         |
| `raise_in_rescue`    | `raise error` in a rescue, which loses the stack trace      | Minor    | Credo               |

### Maintainability

| Key                      | Detects                                           | Severity | Source                        |
| ------------------------ | ------------------------------------------------- | -------- | ----------------------------- |
| `debug_statement`        | `dbg`, `IEx.pry` and `IEx.break!`, also in tests  | Major    | Credo                         |
| `cognitive_complexity`   | A function above 15                               | Critical | Sonar S3776                   |
| `query_in_loop`          | A query for one row or a preload for each element | Major    | Ecto docs                     |
| `append_in_loop`         | `acc ++ [item]` as the result of `Enum.reduce`    | Major    | Elixir docs                   |
| `too_many_parameters`    | More than 7 parameters                            | Major    | Sonar S107, Elixir docs       |
| `expensive_empty_check`  | `length(list) == 0`                               | Minor    | Credo                         |
| `io_inspect`             | `IO.inspect` as a debug print                     | Major    | Credo                         |
| `missing_moduledoc`      | A module without `@moduledoc`                     | Minor    | Credo                         |
| `function_names`         | Names that are not snake_case                     | Minor    | Elixir naming conventions     |
| `module_attribute_names` | Names that are not snake_case                     | Minor    | Elixir naming conventions     |
| `module_names`           | Names that are not PascalCase                     | Minor    | Elixir naming conventions     |
| `large_module`           | More than 500 lines, off by default               | Minor    | Sonar S104                    |
| `pipe_chain_start`       | A pipe that starts with a call, off by default    | Minor    | Credo, off by default as well |

Cognitive complexity follows the SonarSource paper, for Elixir: `if`, `unless`, `case`, `for`, `receive`, `with ... else` and `rescue` cost one plus their nesting. `cond` costs one more for each extra clause. An anonymous function adds nesting but costs nothing itself, and neither do the clauses of a function.

## Left to other tools on purpose

| Tool      | What it covers                                                                                                    |
| --------- | ----------------------------------------------------------------------------------------------------------------- |
| Compiler  | Type errors, unused variables and clauses, comparison of different types, hard deprecations such as `'charlists'` |
| Formatter | Layout                                                                                                            |
| Credo     | Style, `Mix.env` at run time, soft deprecations. Import its SARIF report, see the README                          |
| Sobelow   | Headers, CSP, HTTPS and cookies in the Phoenix config, `.eex` and `.heex` files. Import its SARIF report          |
| Dialyzer  | Contracts in `@spec`. `mix dialyzer` has no report format that SonarQube imports                                  |
| mix_audit | Dependencies with known vulnerabilities                                                                           |

## Not implemented

| Idea                                                  | Reason                                                                                           |
| ----------------------------------------------------- | ------------------------------------------------------------------------------------------------ |
| `_ -> nil` in a `rescue` (swallowed exception)        | Tried on 4 projects: 11 findings, most of them on purpose, such as `valid?/1` functions          |
| `Mix.env` inside a function                           | Tried on 9 projects: 8 findings, no crash, as those projects run or ship Mix in production       |
| `raw(variable)` and `raw(function())`                 | Tried: 11 findings, mostly markup made by the application itself                                 |
| Table names in SQL text                               | Cannot be a parameter. All 5 findings came from the code itself, not from users                  |
| `EEx.eval_string` as code evaluation                  | 4 of 4 findings were templates of the application itself                                         |
| `Repo.all` in a loop                                  | The one finding ran a few different queries, which cannot be joined                              |
| Request data across functions and files               | Needs a call graph and types                                                                     |
| `.eex` and `.heex` files                              | Need an HTML-aware parser. `~H` in `.ex` files is covered                                        |
| Unsupervised processes, blocking GenServer calls      | Not visible in one file                                                                          |
| Timing attacks (`token == other`)                     | Most comparisons with such names are harmless, `Plug.Crypto.secure_compare/2` cannot be required |
| Rule parameters, for example the complexity threshold | Nobody asked for them yet                                                                        |

## How a rule is tested

`src/test/resources/rules/<key>.ex` holds code with `Noncompliant` on each line that must be reported. The test fails on a missing issue and on an extra one.
