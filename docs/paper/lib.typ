// =============================================================================
//  Vilnius University of Applied Sciences (Vilnius UAS / VIKO)
//  Typst template for written academic papers
//  (reports, essays, coursework, project papers, practice reports)
//
//  Implements "General Requirements for Written Academic Papers"
//  (Order No V-64 of 3 March 2021; Academic Council Resolution No AT N-9,
//  amended by No AT N-2 of 26 February 2021).
//
//  Section references like [§2] point to chapters of that document.
// =============================================================================

// ---------------------------------------------------------------------------
//  Constants
// ---------------------------------------------------------------------------

// [§2] "non-styled Times New Roman". Liberation Serif / TeX Gyre Termes / Tinos
// are metric-compatible fallbacks for systems without Times New Roman.
#let _fonts = ("Times New Roman", "Liberation Serif", "TeX Gyre Termes")
#let _math-fonts = ("STIX Two Math", "TeX Gyre Termes Math", "New Computer Modern Math")

// Line spacing, calibrated so that line pitch matches MS Word for Times New
// Roman (single = 1.15 em, 1.5 lines = 1.725 em). Text edges are set to the
// font's ascender/descender (1.107 em), so leading = pitch - 1.107 em.
#let _lead-single = 0.043em
#let _lead-onehalf = 0.618em
#let _pitch-onehalf = 1.725em

// [§2] Page margins.
#let _margin-portrait = (left: 3cm, top: 2cm, bottom: 2cm, right: 1cm)
#let _margin-landscape = (top: 3cm, left: 2cm, bottom: 2cm, right: 1cm)

// [§2] Paragraph indent 1.27 cm.
#let _indent = 1.27cm

// Supplement used to mark annex headings (also shown by @references).
#let _annex-supplement = [Annex]
#let _is-annex(h) = h.supplement == _annex-supplement

// ---------------------------------------------------------------------------
//  Helpers the author may use inside the document
// ---------------------------------------------------------------------------

/// Unnumbered structural part heading (INTRODUCTION, CONCLUSIONS, PROPOSALS …).
/// [§1] The introduction, conclusions and references are not numbered.
#let part(title, outlined: true) = heading(level: 1, numbering: none, outlined: outlined, title)

/// Landscape page for wide tables [§2]: A4 landscape, top 3 cm, left 2 cm,
/// bottom 2 cm, right 1 cm. (The document recommends putting such tables into
/// an annex.)
// Implemented as a scoped `set page` (not `page(...)[...]`) so that a heading
// at the top of the landscape page does not produce an empty page first.
#let landscape(body) = {
  set page(flipped: true, margin: _margin-landscape)
  body
}

/// Figure with an optional source line placed after the caption [§3.2].
///   #fig(image("x.png"), caption: [Profit dynamics …], source: [Carroll, 1979])
///   #fig(..., source: [Compiled by the author based on …], source-prefix: none)
#let fig(body, caption: none, source: none, source-prefix: [Source: ], label: none, ..args) = {
  let f = figure(body, caption: caption, kind: image, ..args)
  if label != none { [#f#label] } else { f }
  if source != none {
    // Rendered directly after the caption, same alignment.
    v(-_pitch-onehalf + _lead-onehalf)
    align(center, block(par(first-line-indent: 0pt, justify: false)[#source-prefix#source]))
  }
}

/// Table figure with an optional note / source rendered under the table in
/// 10 pt regular [§2 "notes … below tables shall be in 10 pt regular font"].
///   #tbl(caption: [...], note: [Source: …], label: <tab-x>, table(...))
#let tbl(body, caption: none, note: none, label: none, ..args) = {
  let content = if note == none { body } else {
    stack(dir: ttb, spacing: 0.5em, body,
      align(left, par(first-line-indent: 0pt, justify: false, text(size: 10pt, note))))
  }
  let f = figure(content, caption: caption, kind: table, ..args)
  if label != none { [#f#label] } else { f }
}

/// Explanation of variables after a formula [§2]:
///   where:
///   FS – final score;
///   x₄ – project work.
#let where(..pairs) = {
  let items = pairs.pos()
  block(above: _lead-onehalf, below: _lead-onehalf, inset: (left: _indent), {
    set par(first-line-indent: 0pt, justify: false)
    par[where:]
    for (i, (sym, desc)) in items.enumerate() {
      let end = if i == items.len() - 1 { "." } else { ";" }
      par[#sym – #desc#end]
    }
  })
}

/// Long verbatim citation (> 40 words) as a separate paragraph indented
/// 1.27 cm from the margin [§3.2].
#let longquote(body) = block(
  inset: (left: _indent),
  above: _lead-onehalf, below: _lead-onehalf,
  par(first-line-indent: 0pt, body),
)

/// Number with class separator (non-breaking space) and decimal comma [§2]:
///   #num(100000) → 100 000 ;  #num(2.1, digits: 2) → 2,10
#let num(value, digits: none) = {
  let neg = value < 0
  let v = calc.abs(value)
  let s = if digits == none { str(v) } else {
    let r = str(calc.round(v, digits: digits))
    let parts = r.split(".")
    let frac = if parts.len() > 1 { parts.at(1) } else { "" }
    if digits > 0 { parts.at(0) + "." + frac + "0" * (digits - frac.len()) } else { parts.at(0) }
  }
  let (int-part, ..rest) = s.split(".")
  let groups = ()
  let chars = int-part.clusters()
  let n = chars.len()
  for (i, c) in chars.enumerate() {
    if i > 0 and calc.rem(n - i, 3) == 0 { groups.push("\u{00A0}") }
    groups.push(c)
  }
  let out = groups.join()
  if rest.len() > 0 { out += "," + rest.at(0) }
  if neg { out = "−" + out }
  out
}

/// List of abbreviations [§1 part 3, Annex 2].
///   #abbreviations(("AD", [atopic dermatitis]), ("BA", [biogenic amines]))
#let abbreviations(title: [Explanation of abbreviations], ..pairs) = {
  part(title)
  for (abbr, desc) in pairs.pos() { par[#abbr – #desc] }
}

/// Glossary of key terms [Annex 2]. Put it on the same page as the list of
/// abbreviations with `new-page: false`.
#let glossary(title: [Glossary of key terms], new-page: false, body) = {
  if new-page { part(title) } else {
    heading(level: 1, numbering: none, outlined: true, supplement: [nobreak], title)
  }
  body
}

/// List of references [§2, §3.3]: separate page, sources numbered in Arabic
/// numerals with automatic numbering, Times New Roman 12 pt regular, single
/// line spacing, 6 pt after each entry, left aligned.
///
/// Either give a `bibliography(...)` (uses the bundled numbered APA style) or a
/// manual numbered list written with `+` items in alphabetical order.
#let references(title: [References], body) = {
  part(title)
  set par(leading: _lead-single, spacing: _lead-single + 6pt, justify: false, first-line-indent: 0pt)
  set enum(numbering: "1.", spacing: _lead-single + 6pt, indent: 0pt, body-indent: 0.5em)
  set bibliography(title: none, style: bytes(read("viko-apa.csl", encoding: none)))
  // Bibliography entries: numbered with a hanging label, like the enum.
  show bibliography: set par(hanging-indent: 0pt)
  body
}

/// Switch to the annex section [§1 part 10]. After this, every level-1 heading
/// (`= Title`) becomes "ANNEX n" + title on a new page. Annex pages are not
/// numbered and appear in the table of contents without page numbers.
#let annexes(body) = {
  counter(heading).update(0)
  set heading(numbering: "1", supplement: _annex-supplement)
  set page(numbering: none, footer: none)
  body
}

// ---------------------------------------------------------------------------
//  Title page [§2 "Structure and formatting of a title page", Annex 1]
// ---------------------------------------------------------------------------

#let _title-page(
  institution, faculty, department, programme, authors, group, title,
  paper-type, supervisor, date, date-label, supervisor-label, city, year,
) = {
  set par(first-line-indent: 0pt, justify: false, leading: _lead-onehalf, spacing: _lead-onehalf)
  set align(center)

  // Institution, faculty, department, programme: 1.5 spacing, centred.
  text(weight: "bold", upper(institution))
  if faculty != none { linebreak(); text(weight: "bold", upper(faculty)) }
  if department != none { linebreak(); text(weight: "bold", department) }
  if programme != none { linebreak(); programme }

  v(1fr)
  // Author(s) and group: bold 14 pt, centred.
  {
    set text(size: 14pt, weight: "bold")
    let names = if type(authors) == array { authors } else { (authors,) }
    names.join(linebreak())
    if group != none { linebreak(); group }
  }

  v(1.2fr)
  // Title: bold 14 pt, ALL CAPS, single line spacing, centred.
  par(leading: _lead-single, text(size: 14pt, weight: "bold", upper(title)))
  v(0.8em)
  // Type of paper: bold 12 pt, centred, 1.5 spacing.
  if paper-type != none { text(weight: "bold", paper-type) }

  v(1fr)
  // Supervisor and date: regular 12 pt, at 9 cm (left tab), 1.5 spacing.
  align(left, pad(left: 9cm, {
    if supervisor != none { [#supervisor-label #supervisor] }
    if supervisor != none and date != none { linebreak() }
    if date != none { [#date-label #date] }
  }))

  v(1.4fr)
  // City and year: regular 12 pt, centred, 1.5 spacing.
  [#city \ #year]
}

// ---------------------------------------------------------------------------
//  Main template
// ---------------------------------------------------------------------------

#let paper(
  // Title page
  institution: [Vilnius University of Applied Sciences],
  faculty: none,              // e.g. [Faculty of Economics]
  department: none,           // e.g. [Department of Accounting]
  programme: none,            // e.g. [Accounting (state code 6531LX038)]
  authors: (),                // e.g. ([First name Last name],)
  group: none,                // e.g. [BA2XA Group]
  title: none,
  paper-type: none,           // e.g. [Coursework on Financial Accounting]
  supervisor: none,           // e.g. [Lecturer Vardė Pavardienė]
  date: none,                 // e.g. [10 02 2021]
  city: [Vilnius],
  year: datetime.today().year(),
  // Front matter
  contents: true,
  list-of-tables: auto,       // auto = only if the paper contains tables
  list-of-figures: auto,      // auto = only if the paper contains figures
  front-matter: none,         // content placed after the contents (e.g. #abbreviations)
  // Labels (translate for Lithuanian papers)
  lang: "en",
  contents-title: [Contents],
  tables-title: [List of tables],
  figures-title: [List of figures],
  table-supplement: [Table],
  figure-supplement: [Figure],
  formula-supplement: [formula],
  supervisor-label: [Supervisor],
  date-label: [Date of submission:],
  // Chapter headings: the text of §2 says "justified"; set to center if your
  // faculty prefers the centred look used in the requirements document itself.
  chapter-align: left,
  // Start every numbered chapter on a new page (structural parts always do).
  chapter-pagebreak: true,
  body,
) = {
  // --- Document metadata ----------------------------------------------------
  let names = if type(authors) == array { authors } else { (authors,) }
  let plain(c) = if type(c) == str { c } else if c == none { "" } else if c.has("text") { c.text } else if c.has("children") { c.children.map(plain).join() } else if c.has("body") { plain(c.body) } else { "" }
  set document(title: plain(title), author: names.map(plain))

  // --- Page [§2] --------------------------------------------------------------
  // A4, portrait margins L 3 cm, T/B 2 cm, R 1 cm.
  // Page counting starts at the title page; numbers are printed from the table
  // of contents (page 2), bottom centre, Arabic numerals without dots or dashes,
  // 10 pt.
  set page(
    paper: "a4",
    margin: _margin-portrait,
    numbering: "1",
    number-align: center + bottom,
    footer: context {
      let n = counter(page).get().first()
      if n > 1 { align(center, text(size: 10pt, str(n))) }
    },
  )

  // --- Body text [§2] ---------------------------------------------------------
  // Times New Roman 12 pt, 1.5 spacing, justified, first-line indent 1.27 cm,
  // 0 pt before/after paragraphs.
  set text(font: _fonts, size: 12pt, lang: lang, top-edge: "ascender", bottom-edge: "descender", hyphenate: false)
  set par(
    justify: true,
    leading: _lead-onehalf,
    spacing: _lead-onehalf,
    first-line-indent: (amount: _indent, all: true),
  )
  show math.equation: set text(font: _math-fonts)

  // Lists: bullets "•", numbered items "1." — aligned with the paragraph indent.
  set list(indent: _indent, marker: [•], spacing: _lead-onehalf)
  set enum(indent: _indent, numbering: "1.", spacing: _lead-onehalf)
  show list: set par(first-line-indent: 0pt)
  show enum: set par(first-line-indent: 0pt)

  // --- Headings [§2] ----------------------------------------------------------
  set heading(numbering: "1.1.")
  show heading: set text(size: 14pt, weight: "bold")
  show heading: set par(first-line-indent: 0pt, leading: _lead-single, justify: true)

  show heading.where(level: 1): it => {
    let annex = _is-annex(it)
    let keep-page = it.supplement == [nobreak]
    let structural = it.numbering == none
    if annex or structural or chapter-pagebreak {
      if not keep-page { pagebreak(weak: true) }
    }
    set block(above: _lead-onehalf + 6pt, below: _lead-onehalf + 6pt)
    if annex {
      // "ANNEX n" in the top right corner, then the title centred, bold caps.
      block(width: 100%, below: _lead-onehalf + 6pt, align(right, text(size: 12pt,
        upper([#it.supplement #counter(heading).display("1")]))))
      block(width: 100%, align(center, upper(it.body)))
    } else if structural {
      // Structural part: new page, CAPITALS, bold 14 pt, centred, single
      // spacing, 6 pt above and below.
      block(width: 100%, align(center, upper(it.body)))
    } else {
      // Chapter: "1." Arabic, CAPITALS, bold 14 pt, justified, single spacing,
      // 6 pt above and below.
      block(width: 100%, align(chapter-align, upper([#counter(heading).display(it.numbering) #it.body])))
    }
  }
  // Sub-chapter "1.1.": lower case, bold 14 pt, justified, single, 6 pt / 6 pt.
  show heading.where(level: 2): set block(above: _lead-onehalf + 6pt, below: _lead-onehalf + 6pt)
  // Section "1.1.1.": lower case, bold 12 pt, justified, single, 12 pt / 6 pt.
  show heading.where(level: 3): set text(size: 12pt)
  show heading.where(level: 3): set block(above: _lead-onehalf + 12pt, below: _lead-onehalf + 6pt)
  show heading.where(level: 4): set text(size: 12pt)

  // --- Figures and tables [§2] ------------------------------------------------
  // Tables: number + title ABOVE the table; figures: number + title BELOW.
  // 12 pt, regular, sentence case, centred, "Table 1. Title" (no full stop at
  // the end); 1.5 line spacing between title and object; numbered
  // consecutively in Arabic numerals. Figures are never floated: they stay
  // where they are inserted (after the paragraph that refers to them).
  set figure(gap: _lead-onehalf + 0.4em)
  show figure.where(kind: table): set figure(supplement: table-supplement)
  show figure.where(kind: image): set figure(supplement: figure-supplement)
  show figure.where(kind: table): set figure.caption(position: top)
  show figure.where(kind: image): set figure.caption(position: bottom)
  set figure.caption(separator: [. ])
  show figure.caption: set text(size: 12pt, weight: "regular")
  show figure.caption: set par(first-line-indent: 0pt, justify: false, leading: _lead-onehalf)
  show figure: set block(above: _pitch-onehalf, below: _pitch-onehalf)
  // Tables may run over several pages; the header row repeats on each page.
  show figure.where(kind: table): set block(breakable: true)

  // Table content: 12 pt regular; row/column headings left-aligned, numeric
  // values centred (automatic for cells that contain only a number).
  set table(stroke: 0.5pt + black, inset: (x: 5pt, y: 3pt))
  show table: set align(left + horizon)
  show table: set par(first-line-indent: 0pt, justify: false, leading: _lead-single, spacing: _lead-single)
  show table.cell: it => {
    let b = it.body
    let t = if b.has("text") { b.text } else { none }
    if t != none and t.match(regex("^[\s\u{00A0}\u{202F}]*[-+−–]?[\d\s\u{00A0}\u{202F},.%€$]+[\s\u{00A0}\u{202F}]*$")) != none {
      set align(center + horizon)
      it
    } else { it }
  }
  show table.cell.where(y: 0): set text(weight: "bold")

  // --- Formulas [§2] ----------------------------------------------------------
  // Centred, numbered in ascending order "(1)" at the right, blank line before
  // and after; referenced in the text as "(formula 2)".
  set math.equation(numbering: "(1)", supplement: formula-supplement)
  show math.equation.where(block: true): set block(above: _pitch-onehalf + _lead-onehalf, below: _pitch-onehalf + _lead-onehalf)
  show ref: it => {
    let el = it.element
    if el != none and el.func() == math.equation {
      link(el.location(), [#formula-supplement #numbering("1", ..counter(math.equation).at(el.location()))])
    } else if el != none and el.func() == heading and _is-annex(el) {
      link(el.location(), [#el.supplement #numbering("1", ..counter(heading).at(el.location()))])
    } else { it }
  }

  // --- Quotes -----------------------------------------------------------------
  set quote(block: true)
  show quote.where(block: true): it => longquote(it.body)

  // --- Table of contents and lists [§2] ---------------------------------------
  // Headings in Times New Roman 12 pt, 1.5 spacing; chapter headings in
  // capitals and bold; dotted leaders to the page number.
  set outline(indent: auto)
  show outline: set par(first-line-indent: 0pt, leading: _lead-onehalf, spacing: _lead-onehalf, justify: false)
  show outline.entry: set block(above: _lead-onehalf, below: _lead-onehalf)
  set outline.entry(fill: box(width: 1fr, repeat([.], gap: 0.15em)))

  // =========================================================================
  //  Output
  // =========================================================================

  // Title page (page 1, counted but not numbered).
  page(footer: none, _title-page(
    institution, faculty, department, programme, names, group, title,
    paper-type, supervisor, date, date-label, supervisor-label, city, year,
  ))

  // Table of contents (page 2).
  if contents {
    heading(level: 1, numbering: none, outlined: false, contents-title)
    {
      show outline.entry: it => {
        let el = it.element
        if el.func() == heading and _is-annex(el) {
          // Annex pages are not numbered → no page number in the contents.
          link(el.location(), it.indented(none, upper([#el.supplement #numbering("1", ..counter(heading).at(el.location())). #el.body])))
        } else if it.level == 1 {
          link(el.location(), it.indented(strong(it.prefix()), upper(strong(it.inner()))))
        } else { it }
      }
      outline(title: none, target: heading.where(outlined: true))
    }
  }

  // Front matter such as the list of abbreviations comes before the lists of
  // tables and figures [§1].
  if front-matter != none { front-matter }

  // Lists of tables and figures, each on a separate page [§1, Annexes 3–4].
  let fig-list(show-it, kind, t) = context {
    let has = query(figure.where(kind: kind)).len() > 0
    if show-it == true or (show-it == auto and has) {
      part(t)
      show outline.entry: it => link(it.element.location(), it.indented(none,
        [#it.element.supplement #numbering(it.element.numbering, ..it.element.counter.at(it.element.location())). #it.element.caption.body#box(width: 1fr, repeat([.], gap: 0.15em))#it.page()]))
      outline(title: none, target: figure.where(kind: kind))
    }
  }
  fig-list(list-of-tables, table, tables-title)
  fig-list(list-of-figures, image, figures-title)

  body
}
