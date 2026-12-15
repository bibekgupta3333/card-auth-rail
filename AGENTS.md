# Repository Guidelines

This workspace starts without source files, build configuration, or Git history. Update this guide as the project adds the files and tools contributors need.

## Project Structure & Module Organization

When the first modules land, list the application entry points and the directories that contain source code, tests, fixtures, and assets. Keep examples tied to paths that exist in the repository.

## Build, Test, and Development Commands

Once tooling is configured, document the commands a contributor can run from the repository root to install dependencies, build the project, run it locally, and check changes. Include any required runtime version or local setup.

## Coding Style & Testing

Follow the formatter, linter, and naming conventions established by the project as they are added. When a test runner is configured, record where tests live, how test files are named, and how to run a single test or the full suite. Record coverage targets when the project defines them.

## Commits & Pull Requests

Use a short commit subject that describes the change. In pull requests, summarize the behavior change and the checks you ran. Link related issues when available and include screenshots for visible changes when they help explain the result.

## Codebase Discovery

Once source code is present, index the repository with codebase-memory-mcp if needed. Use `search_graph` to find symbols, `trace_path` to follow calls, and `get_code_snippet` to read symbol definitions. Use `query_graph` for more complex graph queries and `get_architecture` for an overview. Use text search for literals, configuration, and other non-code files, or when the graph lacks the needed results.
