// Search and filters for /inventory. The filters live in the URL, so a filtered view can be linked.
(function () {
  var root = document.getElementById('juno-inventory');
  if (!root) { return; }
  var form = document.getElementById('juno-inv-controls');
  var chips = form.querySelector('.juno-inv-chips');
  var toggle = form.querySelector('.juno-inv-toggle');
  var selects = form.querySelector('.juno-inv-selects');
  var clear = form.querySelector('.juno-inv-clear');
  var count = form.querySelector('.juno-inv-count');
  var empty = root.querySelector('.juno-inv-empty');
  var addOn = / \(add-on\)$/;
  var state = { type: '', family: '', connection: '', board: '' };
  var body = root.querySelector('tbody');
  var headers = Array.from(root.querySelectorAll('thead th'));
  var columns = headers.map(function (th) { return th.textContent.trim(); });
  var sort = { column: -1, descending: false };

  function fold(text) {
    return text.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/\s+/g, ' ');
  }

  var rows = Array.from(root.querySelectorAll('tbody tr')).map(function (tr) {
    var boards = Array.from(tr.querySelectorAll('.juno-inv-boards span')).map(function (span) { return span.textContent; });
    return {
      element: tr,
      sortKeys: Array.from(tr.cells).map(function (td, index) {
        return (index ? td : td.firstElementChild).textContent.trim();
      }),
      type: tr.dataset.type.split(', '),
      family: [tr.dataset.family],
      connection: [tr.dataset.connection],
      board: boards.map(function (board) { return board.replace(addOn, ''); }),
      text: fold(tr.textContent + ' ' + tr.dataset.related)
    };
  });

  function valuesOf(key) {
    var values = [];
    rows.forEach(function (row) {
      row[key].forEach(function (value) {
        if (value && values.indexOf(value) < 0) { values.push(value); }
      });
    });
    return values;
  }

  function chip(label, value) {
    var button = document.createElement('button');
    button.type = 'button';
    button.textContent = label;
    button.dataset.value = value;
    button.addEventListener('click', function () {
      state.type = state.type === value ? '' : value;
      update();
    });
    chips.appendChild(button);
  }
  chip('All', '');
  // In the order of each row's first type, so a second type does not move its chip forward.
  rows.map(function (row) { return row.type[0]; })
    .filter(function (type, index, all) { return all.indexOf(type) === index; })
    .forEach(function (type) { chip(type, type); });

  ['family', 'connection', 'board'].forEach(function (key) {
    var select = form.elements[key];
    valuesOf(key).sort(function (a, b) { return a.localeCompare(b); }).forEach(function (value) {
      select.add(new Option(value, value));
    });
    select.addEventListener('change', function () {
      state[key] = select.value;
      update();
    });
  });

  // Column headers sort A to Z, then Z to A. On phones, where the cards have no header, a select does the same.
  var sortSelect = form.elements.sort;
  headers.forEach(function (th, index) {
    var button = document.createElement('button');
    button.type = 'button';
    button.className = 'juno-inv-sort';
    button.textContent = columns[index];
    button.addEventListener('click', function () {
      sort = { column: index, descending: sort.column === index && !sort.descending };
      update();
    });
    th.textContent = '';
    th.appendChild(button);
    sortSelect.add(new Option(columns[index] + ' A–Z', columns[index].toLowerCase()));
    sortSelect.add(new Option(columns[index] + ' Z–A', '-' + columns[index].toLowerCase()));
  });
  sortSelect.addEventListener('change', function () {
    setSort(sortSelect.value);
    update();
  });

  function setSort(value) {
    var descending = value.charAt(0) === '-';
    var name = value.replace(/^-/, '').toLowerCase();
    var column = columns.findIndex(function (label) { return label.toLowerCase() === name; });
    sort = { column: column, descending: column >= 0 && descending };
  }

  function sortValue() {
    return sort.column < 0 ? '' : (sort.descending ? '-' : '') + columns[sort.column].toLowerCase();
  }

  function applySort() {
    var ordered = rows.slice();
    if (sort.column >= 0) {
      ordered.sort(function (a, b) {
        var x = a.sortKeys[sort.column];
        var y = b.sortKeys[sort.column];
        // Empty cells stay last in both directions; equal ones keep the page's own order.
        if (!x || !y) { return (x ? 0 : 1) - (y ? 0 : 1); }
        var order = x.localeCompare(y, 'en', { sensitivity: 'base', numeric: true });
        return sort.descending ? -order : order;
      });
    }
    ordered.forEach(function (row) { body.appendChild(row.element); });
    headers.forEach(function (th, index) {
      if (index === sort.column) {
        th.setAttribute('aria-sort', sort.descending ? 'descending' : 'ascending');
      } else {
        th.removeAttribute('aria-sort');
      }
    });
    sortSelect.value = sortValue();
  }

  function apply() {
    applySort();
    var words = fold(form.elements.q.value).split(' ').filter(Boolean);
    var shown = 0;
    rows.forEach(function (row) {
      var visible = Object.keys(state).every(function (key) {
        return !state[key] || row[key].indexOf(state[key]) >= 0;
      }) && words.every(function (word) { return row.text.indexOf(word) >= 0; });
      row.element.hidden = !visible;
      if (visible) { shown++; }
    });
    chips.querySelectorAll('button').forEach(function (button) {
      button.setAttribute('aria-pressed', String(button.dataset.value === state.type));
    });
    var active = 0;
    ['family', 'connection', 'board'].forEach(function (key) {
      form.elements[key].value = state[key];
      if (state[key]) { active++; }
    });
    toggle.textContent = active ? 'Filters (' + active + ')' : 'Filters';
    clear.hidden = !active && !state.type && !words.length && sort.column < 0;
    count.textContent = shown + (shown === 1 ? ' item' : ' items');
    empty.hidden = shown > 0;
  }

  function update() {
    apply();
    var params = new URLSearchParams();
    if (form.elements.q.value.trim()) { params.set('q', form.elements.q.value.trim()); }
    Object.keys(state).forEach(function (key) {
      if (state[key]) { params.set(key, state[key]); }
    });
    if (sort.column >= 0) { params.set('sort', sortValue()); }
    var query = params.toString();
    history.replaceState(null, '', location.pathname + (query ? '?' + query : '') + location.hash);
  }

  form.elements.q.addEventListener('input', update);
  form.addEventListener('submit', function (event) { event.preventDefault(); });
  toggle.addEventListener('click', function () {
    var open = selects.classList.toggle('open');
    toggle.setAttribute('aria-expanded', String(open));
  });
  clear.addEventListener('click', function () {
    form.elements.q.value = '';
    Object.keys(state).forEach(function (key) { state[key] = ''; });
    setSort('');
    update();
  });

  // Values in the URL match without regard to case; an unknown one is ignored.
  var params = new URLSearchParams(location.search);
  form.elements.q.value = params.get('q') || '';
  Object.keys(state).forEach(function (key) {
    var wanted = (params.get(key) || '').toLowerCase();
    state[key] = valuesOf(key).find(function (value) { return value.toLowerCase() === wanted; }) || '';
  });
  setSort(params.get('sort') || '');
  form.hidden = false;
  apply();
})();
