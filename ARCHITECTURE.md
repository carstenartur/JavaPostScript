# Architecture

## Dependency rule
The interpreter and graphics model depend only on java.base. Output adapters depend on the graphics model, never the other way around. Java2D is confined to its adapter. No external runtime dependencies.

Source -> Lexer -> Interpreter -> GraphicsState -> immutable GraphicsModel.Page -> PageRenderer<T> -> output

## Responsibilities
- Lexer: lexical analysis, source offsets and token limits.
- Interpreter: execution, operand and dictionary stacks, operator semantics and shared execution budget.
- GraphicsState: graphics semantics and path construction.
- GraphicsModel: immutable output data, page coordinates (y up), no renderer types.
- Viewport: explicit output bounds in points; adapters must not infer bounds.
- PageRenderer: typed output adapter contract.

## Decisions and limitations
The current single Maven module uses package boundaries; split core and adapters into artifacts before publishing if consumers require a java.base-only module. Avoid premature service registries. Paths are stored in page coordinates; strokes retain the painting CTM so anisotropic scaling can be represented. Hairline and singular strokes are rejected by adapters rather than silently approximated. Rendering is not yet a hardened sandbox: geometry complexity, output size and time need dedicated budgets. Java2D currently bounds pixel allocation only. Future work: typed operator registry, structured errors, complete graphics semantics, EPS metadata parser, differential fixtures and architecture checks. Do not copy implementation code from historical iText or Ghostscript.
