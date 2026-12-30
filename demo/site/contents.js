// Keep the number of live buttons bounded. Large jobs are grouped by their
// output position, not by a possibly duplicated or non-numeric printed label.
const $ = id => document.getElementById(id);
const groupSize = 50;
export function contents(go) {
  let index, current, confirmed, maximum, busy, activated, pages, file, inconsistent;
  const technical = $('technical');
  const sections = $('sections');
  const excerpt = $('excerpt');
  function technicalButtons() {
    for (const button of sections.querySelectorAll('[data-page]')) {
      button.disabled = busy || !activated;
      button.hidden = !!inconsistent;
    }
  }
  technical.ontoggle = () => {
    sections.replaceChildren();
    excerpt.hidden = true;
    excerpt.textContent = '';
    if (!technical.open || !index.sections?.length) return;
    $('technicalInfo').textContent = (index.truncated ? 'Limited to 256 sections. ' : '') +
      'Choose a byte offset to read up to 384 bytes of source. Page links follow DSC order.';
    for (const section of index.sections) {
      const row = document.createElement('div');
      const link = document.createElement('button');
      link.textContent = section.type + (section.name ? ' · ' + section.name : '');
      const position = document.createElement('small');
      position.textContent = 'Byte ' + section.offset;
      link.append(position);
      link.onclick = async () => {
        // Read a small slice on demand. A later selection supersedes pending I/O.
        const position = String(section.offset);
        excerpt.dataset.offset = position;
        excerpt.hidden = false;
        excerpt.textContent = 'Reading…';
        try {
          const slice = await file.slice(section.offset,section.offset+384).arrayBuffer();
          if (!link.isConnected || excerpt.dataset.offset !== position) return;
          excerpt.textContent = String.fromCharCode(...new Uint8Array(slice))
            .replace(/[^\t\r\n\x20-\x7e\xa0-\xff]/g,'·');
        } catch {
          if (link.isConnected && excerpt.dataset.offset === position) excerpt.textContent = 'Source unavailable.';
        }
      };
      row.append(link);
      if (section.page) {
        const button = document.createElement('button');
        button.dataset.page = section.page;
        button.textContent = 'Page ' + section.page;
        button.onclick = () => go(section.page);
        row.append(button);
      }
      sections.append(row);
    }
    technicalButtons();
  };
  const category = $('category');
  const list = $('contents');
  const search = $('search');
  function revealSelection() {
    // Adjust only the contents pane, leaving the page and reader scroll intact.
    const active = list.querySelector('[aria-current]');
    if (!active) return;
    const rect = active.getBoundingClientRect();
    const viewport = list.getBoundingClientRect();
    if (rect.top < viewport.top) list.scrollTop -= viewport.top-rect.top;
    else if (rect.bottom > viewport.bottom) list.scrollTop += rect.bottom-viewport.bottom;
  }
  $('tree').ontoggle = revealSelection;
  // Don't detach a focused button or a pressed pointer target mid-click.
  // Multiple incoming batches share the same rows, so one redraw suffices.
  let pending = false;
  function resume() {
    if (pending) requestAnimationFrame(() => { if (pending) draw(true); });
  }
  list.addEventListener('focusout',resume);
  document.addEventListener('pointerup',resume);
  document.addEventListener('pointercancel',resume);
  function draw(refresh = false) {
    // Background batches append pages. Keep the range the reader opened,
    // instead of jumping to the selected page on each update.
    const retain = refresh && list.childElementCount > 0;
    const expanded = retain && list.querySelector('details[open]');
    const range = expanded ? Number(expanded.dataset.start) : undefined;
    const scroll = list.scrollTop;
    const query = search.value.toLowerCase().trim();
    const hints = index.pages.length || index.declared || 0;
    const reached = Math.max(maximum,pages?.length || 0);
    inconsistent = (confirmed != null && hints && confirmed !== hints) || (hints && reached > hints);
    technicalButtons();
    const count = confirmed ?? Math.max(reached, inconsistent ? 0 : hints);
    const labels = inconsistent ? [] : index.pages;
    const warning = inconsistent ? 'DSC differs from output. Labels hidden.' : index.warning;
    $('confidence').textContent = warning || (hints ?
      'DSC labels are hints. Navigation uses output numbers.' : 'No DSC labels. Browse or scan for more pages.');
    $('docTitle').textContent = index.title || 'Pages';
    $('pageCount').textContent = confirmed != null ? confirmed + ' output pages' :
      reached + ' reached' + (hints && !inconsistent ? ' · ' + hints + ' in DSC' : '');
    pending = refresh && list.matches(':focus-within,:active');
    if (pending) return;
    list.replaceChildren();
    const matches = [];
    for (let n = 1; n <= count; n++) {
      const row = labels[n-1];
      const page = pages?.[n-1];
      if (category.value === 'attention') {
        if (!page?.findings.some(f => f.severity !== 'INFO')) continue;
      } else if (category.value === 'findings') {
        if (!page?.findings.length) continue;
      } else if (category.value && page?.coverage.appearance !== category.value) continue;
      if (!query || [n,row?.label,row?.media,page?.resources.fonts,...(page?.findings ?? []).map(f=>f.code)]
        .join(' ').toLowerCase().includes(query)) matches.push(n);
    }
    $('matchCount').textContent = query || category.value ? matches.length + ' matches' : '';
    function items(start) {
      const fragment = document.createDocumentFragment();
      for (const n of matches.slice(start,start+groupSize)) {
        const button = document.createElement('button');
        const number = document.createElement('span');
        number.textContent = n;
        number.setAttribute('aria-label','Output page ' + n);
        const text = document.createElement('bdi');
        const row = labels[n-1];
        const name = /^\d+$/.test(row?.label) ? 'DSC label ' + row.label : row?.label;
        text.textContent = (name || 'Page ' + n) + (row?.media ? ' · ' + row.media : '');
        if (pages?.[n-1]) {
          const {coverage,findings} = pages[n-1];
          const info = document.createElement('small');
          const count = findings.length;
          info.textContent = coverage.appearance.toLowerCase() +
            (count ? ' · ' + count + (count === 1 ? ' finding' : ' findings') : '');
          text.append(info);
        }
        button.append(number,text);
        if (n === current) button.setAttribute('aria-current','page');
        button.disabled = busy || !activated;
        button.onclick = () => go(n);
        fragment.append(button);
      }
      return fragment;
    }
    if (matches.length <= groupSize) {
      list.append(items(0));
      if (retain) list.scrollTop = scroll;
      else revealSelection();
      return;
    }
    const selected = range ?? Math.max(0, matches.indexOf(current));
    for (let start = 0; start < matches.length; start += groupSize) {
      const group = document.createElement('details');
      group.name = 'ranges';
      group.dataset.start = start;
      const title = document.createElement('summary');
      const end = matches[Math.min(start+groupSize, matches.length)-1];
      title.textContent = 'Pages ' + matches[start] + '–' + end;
      group.append(title);
      let initial = retain && selected === start;
      group.ontoggle = () => {
        if (!group.isConnected) return;
        if (group.open) {
          group.replaceChildren(title,items(start));
          if (initial) list.scrollTop = scroll;
          else revealSelection();
          initial = false;
        }
        else group.replaceChildren(title);
      };
      list.append(group);
      if (selected >= start && selected < start + groupSize) group.open = true;
    }
  }
  category.onchange = search.oninput = () => draw();
  return {
    reset() {
      pages = file = undefined;
      technical.open = false;
      technical.hidden = true;
      sections.replaceChildren();
      excerpt.textContent = '';
      category.hidden = true;
      search.value = category.value = '';
      index = {pages:[]};
      current = maximum = 0;
      confirmed = undefined;
      activated = false;
      busy = true;
      draw();
    },
    report(rows,last = confirmed) {
      confirmed = last;
      pages = rows;
      activated = current > 0 || !!rows?.length;
      category.hidden = !rows;
      if (!rows) category.value = '';
      draw(!!rows);
    },
    set(tree,input) {
      file = input;
      index = tree;
      technical.hidden = !index.sections?.length;
      draw();
    },
    update(number,last,working) {
      if (current !== number || confirmed !== last) {
        current = number;
        maximum = Math.max(maximum,number);
        confirmed = last;
        activated = number > 0 || !!pages?.length;
        busy = working;
        draw();
      } else {
        busy = working;
        technicalButtons();
        for (const button of list.querySelectorAll('button')) button.disabled = busy || !activated;
      }
    }
  };
}
