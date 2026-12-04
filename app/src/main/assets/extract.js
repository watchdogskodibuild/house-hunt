/*
 * House Hunt page extractor.
 * Injected into the loaded listing page (inside the app's WebView). Collects everything useful about
 * the property from structured data (JSON-LD, Open Graph, embedded Next.js/app JSON) and falls back to
 * reading the visible text (Hebrew + English patterns). Returns a JSON string.
 */
(function () {
  var doc = document;
  var out = {
    title: '', price: null, rooms: '', size: '', land: '', floor: '', address: '', city: '',
    ownerName: '', phone: '', description: '', images: [], found: [], lat: null, lng: null, features: {}
  };

  // ---------- helpers ----------
  function clean(s) { return (s == null ? '' : String(s)).replace(/\s+/g, ' ').trim(); }
  function txt(v) {
    if (v == null) return '';
    if (typeof v === 'string' || typeof v === 'number') return clean(v);
    if (typeof v === 'object') {
      if (Array.isArray(v)) return v.length ? txt(v[0]) : '';
      return clean(v.text || v.name || v.value || v.title || v.label || '');
    }
    return '';
  }
  function num(v) {
    var s = txt(v).replace(/[^\d.]/g, '');
    if (!s) return null;
    var n = parseFloat(s);
    return isFinite(n) ? n : null;
  }
  function numStr(n) {
    if (n == null) return '';
    var s = String(Math.round(n * 10) / 10);
    return s;
  }
  function meta(names) {
    for (var i = 0; i < names.length; i++) {
      var el = doc.querySelector('meta[property="' + names[i] + '"],meta[name="' + names[i] + '"],meta[itemprop="' + names[i] + '"]');
      if (el && el.getAttribute('content')) return clean(el.getAttribute('content'));
    }
    return '';
  }
  function abs(u) {
    try { return new URL(u, location.href).href; } catch (e) { return ''; }
  }
  function setIf(key, value, source) {
    if (value == null || value === '' || (typeof value === 'number' && !(value > 0))) return;
    if (out[key] == null || out[key] === '' ) {
      out[key] = value;
      out.found.push(key + ':' + source);
    }
  }
  var imgSeen = {};
  function addImage(u) {
    if (!u) return;
    if (typeof u === 'object') u = u.url || u.src || u.contentUrl || u.href || u.original || u.large || u.medium || '';
    if (typeof u !== 'string') return;
    u = abs(u.trim());
    if (!/^https?:/i.test(u)) return;
    if (/\.svg(\?|$)|logo|icon|sprite|avatar|placeholder|pixel|tracking|1x1|blank\.(gif|png)/i.test(u)) return;
    var key = u.split('#')[0];
    if (imgSeen[key]) return;
    imgSeen[key] = true;
    out.images.push(u);
  }

  // Map position: only accepted when it falls inside Israel (keeps out "0,0" and office addresses abroad).
  function setGeo(lat, lng, source) {
    lat = parseFloat(lat); lng = parseFloat(lng);
    if (!(lat > 29.3 && lat < 33.5 && lng > 34.2 && lng < 35.95)) return false;
    if (out.lat == null) { out.lat = lat; out.lng = lng; out.found.push('geo:' + source); }
    return true;
  }
  function geoFromUrl(u) {
    if (!u) return false;
    u = decodeURIComponent(String(u));
    var m = u.match(/!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)/) ||
      u.match(/[?&](?:q|ll|query|destination|center|daddr)=(-?\d+\.\d+)\s*,\s*(-?\d+\.\d+)/) ||
      u.match(/@(-?\d+\.\d+),(-?\d+\.\d+)/);
    return m ? setGeo(m[1], m[2], 'maplink') : false;
  }

  // ---------- 1. JSON-LD (schema.org) ----------
  var ldNodes = [];
  doc.querySelectorAll('script[type="application/ld+json"]').forEach(function (s) {
    try {
      var data = JSON.parse(s.textContent);
      (function walk(n) {
        if (!n || typeof n !== 'object') return;
        if (Array.isArray(n)) { n.forEach(walk); return; }
        ldNodes.push(n);
        if (n['@graph']) walk(n['@graph']);
        ['mainEntity', 'itemOffered', 'about', 'object'].forEach(function (k) { if (n[k]) walk(n[k]); });
      })(data);
    } catch (e) { /* ignore broken JSON-LD */ }
  });
  var skipTypes = /^(WebSite|Organization|BreadcrumbList|SearchAction|WebPage|ListItem|ImageObject|SiteNavigationElement)$/i;
  ldNodes.forEach(function (n) {
    var type = [].concat(n['@type'] || '').join(',');
    if (type && type.split(',').every(function (t) { return skipTypes.test(t); })) return;
    setIf('title', txt(n.name), 'jsonld');
    setIf('description', txt(n.description), 'jsonld');
    var offers = n.offers ? [].concat(n.offers)[0] : null;
    if (offers) setIf('price', num(offers.price || offers.lowPrice || (offers.priceSpecification || {}).price), 'jsonld');
    if (n.price) setIf('price', num(n.price), 'jsonld');
    setIf('rooms', numStr(num(n.numberOfRooms || n.numberOfBedrooms)), 'jsonld');
    if (n.floorSize) setIf('size', numStr(num(n.floorSize.value != null ? n.floorSize.value : n.floorSize)), 'jsonld');
    var lot = n.lotSize || n.landSize || n.plotSize;
    if (lot) setIf('land', numStr(num(lot.value != null ? lot.value : lot)), 'jsonld');
    if (n.floorLevel) setIf('floor', txt(n.floorLevel), 'jsonld');
    var addr = n.address || (n.location && n.location.address);
    if (addr) {
      if (typeof addr === 'string') setIf('address', clean(addr), 'jsonld');
      else {
        setIf('address', txt(addr.streetAddress), 'jsonld');
        setIf('city', txt(addr.addressLocality || addr.addressRegion), 'jsonld');
      }
    }
    var seller = (offers && (offers.seller || offers.offeredBy)) || n.seller || n.agent || n.broker || n.author;
    if (seller && typeof seller === 'object' && !Array.isArray(seller)) {
      setIf('ownerName', txt(seller.name), 'jsonld');
      setIf('phone', txt(seller.telephone), 'jsonld');
    }
    if (n.telephone) setIf('phone', txt(n.telephone), 'jsonld');
    [].concat(n.image || [], n.photo || []).forEach(addImage);
    var g = n.geo || (n.location && n.location.geo) || (addr && addr.geo);
    if (g) setGeo(g.latitude, g.longitude, 'jsonld');
    if (n.latitude && n.longitude) setGeo(n.latitude, n.longitude, 'jsonld');
  });

  // ---------- 2. Embedded app JSON (Next.js __NEXT_DATA__, Nuxt, other JSON blobs) ----------
  var KEYS = {
    price: ['price', 'pricevalue', 'askingprice', 'saleprice', 'totalprice'],
    rooms: ['rooms', 'roomscount', 'numberofrooms', 'roomsnumber', 'roomcount'],
    size: ['squaremeter', 'squaremeters', 'squaremeterbuild', 'builtsquaremeter', 'builtarea', 'livingarea', 'floorsize', 'sqm', 'size', 'area'],
    land: ['plotsize', 'lotsize', 'landsize', 'squaremeterplot', 'plotsquaremeter', 'plotarea', 'landarea', 'lotarea', 'squaremeterlot', 'totalplotsize', 'gardenarea'],
    floor: ['floor', 'floornumber', 'floorlevel'],
    city: ['city', 'cityname', 'town', 'settlement', 'locality'],
    street: ['street', 'streetname', 'streetaddress'],
    house: ['house', 'housenumber', 'housenum', 'buildingnumber'],
    neighborhood: ['neighborhood', 'neighbourhood', 'neighborhoodname', 'area_name'],
    description: ['description', 'info', 'searchtext', 'freetext', 'remarks'],
    contact: ['contactname', 'ownername', 'customername', 'agentname', 'brokername'],
    phone: ['phone', 'phonenumber', 'contactphone', 'mobile', 'telephone', 'phone1'],
    images: ['images', 'imageurls', 'photos', 'pictures', 'media', 'gallery', 'imgurls']
  };
  // Looks keys up in the order listed, so the most specific name wins. For number fields,
  // objects that don't hold a number (e.g. an "area" region object) are skipped.
  function pick(obj, list) {
    var lower = {};
    for (var k in obj) if (Object.prototype.hasOwnProperty.call(obj, k)) lower[k.toLowerCase()] = obj[k];
    var numeric = list === KEYS.price || list === KEYS.rooms || list === KEYS.size || list === KEYS.land;
    for (var i = 0; i < list.length; i++) {
      var v = lower[list[i]];
      if (v == null || v === '') continue;
      if (numeric && typeof v === 'object' && v.value == null && num(v) == null) continue;
      return v;
    }
    return undefined;
  }
  var blobs = [];
  doc.querySelectorAll('script#__NEXT_DATA__, script[type="application/json"], script#__NUXT_DATA__').forEach(function (s) {
    try { blobs.push(JSON.parse(s.textContent)); } catch (e) { }
  });
  try { if (window.__NEXT_DATA__) blobs.push(window.__NEXT_DATA__); } catch (e) { }
  try { if (window.__INITIAL_STATE__) blobs.push(window.__INITIAL_STATE__); } catch (e) { }

  // Breadth-first search for a key inside an object (not into arrays, which hold *other* listings).
  function deep(obj, list, maxDepth) {
    var queue = [[obj, 0]];
    while (queue.length) {
      var item = queue.shift(), o = item[0], d = item[1];
      var v = pick(o, list);
      if (v != null && v !== '') return v;
      if (d >= (maxDepth || 3)) continue;
      for (var k in o) {
        if (!Object.prototype.hasOwnProperty.call(o, k)) continue;
        var c = o[k];
        if (c && typeof c === 'object' && !Array.isArray(c)) queue.push([c, d + 1]);
      }
    }
    return undefined;
  }
  var best = null, bestScore = 0, visited = 0;
  function scoreObj(o) {
    var s = 0;
    if (num(pick(o, KEYS.price)) > 0) s += 3; else return 0; // the listing object itself carries the price
    if (deep(o, KEYS.rooms) != null) s += 2;
    if (deep(o, KEYS.size) != null) s += 1;
    if (deep(o, KEYS.floor) != null) s += 1;
    if (deep(o, KEYS.city) != null || deep(o, KEYS.street) != null) s += 1;
    if (deep(o, KEYS.images) != null) s += 1;
    if (deep(o, KEYS.phone) != null || deep(o, KEYS.contact) != null) s += 1;
    return s;
  }
  function walkJson(n, depth) {
    if (!n || typeof n !== 'object' || depth > 30 || visited > 100000) return;
    visited++;
    if (Array.isArray(n)) { for (var i = 0; i < n.length; i++) walkJson(n[i], depth + 1); return; }
    var sc = scoreObj(n);
    // Strictly greater: the first (usually the main) listing wins over "similar listings" further down.
    if (sc > bestScore) { bestScore = sc; best = n; }
    for (var k in n) if (Object.prototype.hasOwnProperty.call(n, k)) walkJson(n[k], depth + 1);
  }
  blobs.forEach(function (b) { walkJson(b, 0); });

  if (best && bestScore >= 5) {
    var o = best;
    setIf('price', num(pick(o, KEYS.price)), 'app');
    setIf('rooms', numStr(num(deep(o, KEYS.rooms))), 'app');
    var sz = deep(o, KEYS.size);
    if (sz && typeof sz === 'object' && sz.value != null) sz = sz.value;
    setIf('size', numStr(num(sz)), 'app');
    var ld = deep(o, KEYS.land);
    if (ld && typeof ld === 'object' && ld.value != null) ld = ld.value;
    setIf('land', numStr(num(ld)), 'app');
    // Yes/no features, when the site's data has them (e.g. Yad2 "inProperty").
    var FEAT = {
      mamad: ['mamad', 'hasmamad', 'includesecurityroom', 'securityroom', 'saferoom', 'protectedspace', 'shelter', 'ismamad'],
      parking: ['parking', 'hasparking', 'includeparking', 'parkingspots', 'parkingspaces', 'parkings'],
      elevator: ['elevator', 'haselevator', 'includeelevator', 'elevators'],
      storage: ['storage', 'warehouse', 'includewarehouse', 'hasstorage', 'includestorage'],
      balcony: ['balcony', 'hasbalcony', 'includebalcony', 'balconies', 'balconiescount'],
      renovated: ['renovated', 'isrenovated', 'includerenovated'],
      accessible: ['accessibility', 'includeaccessibility', 'accessible', 'disabledaccess', 'isaccessible'],
      ac: ['airconditioner', 'includeairconditioner', 'aircondition', 'airconditioning', 'hasairconditioner'],
      solar: ['boiler', 'sunheater', 'includeboiler', 'solarheater', 'solarwaterheater'],
      bars: ['bars', 'includebars', 'windowbars'],
      furniture: ['furniture', 'furnished', 'includefurniture', 'isfurnished'],
    };
    Object.keys(FEAT).forEach(function (f) {
      var v = deep(o, FEAT[f], 3);
      if (v == null || typeof v === 'object') return;
      var yes = v === true || v === 'true' || v === 'כן' || v === 'yes' || (typeof v === 'number' && v > 0);
      var no = v === false || v === 'false' || v === 'לא' || v === 'no' || v === 0;
      if (yes) out.features[f] = 'yes'; else if (no) out.features[f] = 'no';
    });
    var ga = deep(o, ['gardenarea', 'garden'], 3);
    if (typeof ga === 'number' || typeof ga === 'boolean') out.features.garden = (ga === true || ga > 0) ? 'yes' : 'no';

    var co = deep(o, ['coordinates', 'coords', 'geo', 'geolocation', 'location', 'position', 'latlng', 'point'], 3);
    var geoHolders = [o, co, co && co.coordinates].filter(function (x) { return x && typeof x === 'object'; });
    for (var gh = 0; gh < geoHolders.length && out.lat == null; gh++) {
      var c = geoHolders[gh];
      if (Array.isArray(c) && c.length === 2) { setGeo(c[1], c[0], 'app') || setGeo(c[0], c[1], 'app'); continue; }
      var la = pick(c, ['latitude', 'lat']), lo = pick(c, ['longitude', 'lng', 'lon', 'long']);
      if (la != null && lo != null) setGeo(la, lo, 'app');
    }
    var fl = deep(o, KEYS.floor);
    if (fl != null) setIf('floor', txt(fl) === '0' ? 'קרקע' : txt(fl), 'app');
    if (typeof o.address === 'string') setIf('address', clean(o.address), 'app');
    var street = txt(deep(o, KEYS.street));
    var houseNo = deep(o, KEYS.house);
    if (houseNo && typeof houseNo === 'object') houseNo = houseNo.number != null ? houseNo.number : txt(houseNo);
    if (street) setIf('address', clean(street + ' ' + txt(houseNo)), 'app');
    var city = txt(deep(o, KEYS.city));
    var hood = txt(deep(o, KEYS.neighborhood));
    setIf('city', [hood, city].filter(Boolean).join(', '), 'app');
    setIf('description', txt(deep(o, KEYS.description)), 'app');
    var contact = deep(o, ['contact', 'customer', 'owner', 'agent', 'seller', 'publisher', 'contactinfo'], 2);
    if (contact && typeof contact === 'object') {
      setIf('ownerName', txt(pick(contact, ['name', 'contactname', 'fullname', 'firstname'])), 'app');
      setIf('phone', txt(pick(contact, KEYS.phone)), 'app');
    }
    setIf('ownerName', txt(deep(o, KEYS.contact)), 'app');
    setIf('phone', txt(deep(o, KEYS.phone)), 'app');
    var imgs = deep(o, KEYS.images);
    if (imgs && typeof imgs === 'object') {
      [].concat(Array.isArray(imgs) ? imgs : Object.keys(imgs).map(function (k) { return imgs[k]; })).forEach(addImage);
    }
    var cover = deep(o, ['coverimage', 'mainimage', 'image', 'thumbnail'], 1);
    if (cover) addImage(cover);
  }

  // ---------- Map position from meta tags and embedded map links ----------
  setGeo(meta(['place:location:latitude', 'og:latitude', 'latitude']), meta(['place:location:longitude', 'og:longitude', 'longitude']), 'meta');
  var gp = meta(['geo.position', 'ICBM']);
  if (gp) { var gpp = gp.split(/[;,]/); setGeo(gpp[0], gpp[1], 'meta'); }
  doc.querySelectorAll('a[href*="maps"], iframe[src*="maps"], img[src*="staticmap"], a[href*="waze.com"]').forEach(function (el) {
    if (out.lat == null) geoFromUrl(el.getAttribute('href') || el.getAttribute('src'));
  });

  // ---------- 3. Open Graph / meta ----------
  setIf('title', meta(['og:title', 'twitter:title']), 'meta');
  setIf('description', meta(['og:description', 'description', 'twitter:description']), 'meta');
  setIf('price', num(meta(['product:price:amount', 'og:price:amount', 'price'])), 'meta');
  setIf('address', meta(['og:street-address', 'place:location:address']), 'meta');
  setIf('city', meta(['og:locality']), 'meta');
  doc.querySelectorAll('meta[property="og:image"],meta[property="og:image:url"],meta[name="twitter:image"],link[rel="image_src"]').forEach(function (m) {
    addImage(m.getAttribute('content') || m.getAttribute('href'));
  });

  // ---------- 4. Visible text fallbacks ----------
  var root = doc.querySelector('main, article, [role="main"]') || doc.body;
  var text = root ? (root.innerText || root.textContent || '') : '';
  var flat = text.replace(/[\u200e\u200f\u202a-\u202e]/g, '');

  function firstMatch(patterns) {
    for (var i = 0; i < patterns.length; i++) {
      var m = flat.match(patterns[i]);
      if (m) return m[1];
    }
    return '';
  }
  var N = '(\\d{1,3}(?:[,.]\\d{3})+|\\d{4,9})';
  if (out.price == null) {
    var p = firstMatch([
      new RegExp('₪\\s*' + N),
      new RegExp(N + '\\s*(?:₪|ש["״\']?ח|ש״ח|NIS|ILS)', 'i'),
      new RegExp('(?:מחיר|Price)\\s*:?\\s*\\n?\\s*₪?\\s*' + N, 'i'),
      new RegExp('[$€£]\\s*' + N),
    ]);
    var pv = p ? parseInt(p.replace(/[,.]/g, ''), 10) : NaN;
    if (pv >= 1000) setIf('price', pv, 'text');
  }
  setIf('rooms', firstMatch([
    /(\d{1,2}(?:\.5)?)\s*\n?\s*(?:חדרים|חד['׳]|חדר)/,
    /חדרים\s*:?\s*\n?\s*(\d{1,2}(?:\.5)?)/,
    /(\d{1,2}(?:\.5)?)\s*(?:rooms?|bedrooms?|beds?)\b/i,
    /(?:rooms?|bedrooms?)\s*:?\s*\n?\s*(\d{1,2}(?:\.5)?)/i,
  ]), 'text');
  // Land / plot size first, so it is never mistaken for the house size.
  var LAND_WORDS = /(?:מגרש|קרקע|חצר|גינה|גן|מרפסת|lot|plot|land|garden|yard|balcony|terrace)/i;
  var landM2 = firstMatch([
    /(?:גודל|שטח)\s*(?:ה)?מגרש\s*(?:במ["״']ר)?\s*:?\s*\n?\s*(\d{1,3}(?:,\d{3})+|\d{2,6})/,
    /מגרש\s*(?:של\s*)?(\d{1,3}(?:,\d{3})+|\d{2,6})\s*(?:מ["״']ר|מטר)/,
    /(\d{1,3}(?:,\d{3})+|\d{2,6})\s*(?:מ["״']ר|מטר)\s*(?:מגרש|קרקע)/,
    /(?:lot|plot|land)(?:\s*size)?\s*:?\s*\n?\s*(\d{1,3}(?:,\d{3})+|\d{2,6})/i,
    /(\d{1,3}(?:,\d{3})+|\d{2,6})\s*(?:sqm|sq\.?\s?m|m²|m2)\s*(?:lot|plot|land)/i,
  ]);
  if (landM2) setIf('land', landM2.replace(/,/g, ''), 'text');
  var dunam = flat.match(/(\d+(?:\.\d+)?)\s*דונם/);
  if (dunam) setIf('land', numStr(parseFloat(dunam[1]) * 1000), 'text');
  else if (/חצי\s*דונם/.test(flat)) setIf('land', '500', 'text');
  else if (/רבע\s*דונם/.test(flat)) setIf('land', '250', 'text');
  else if (/דונם\s*וחצי/.test(flat)) setIf('land', '1500', 'text');

  // House size: labelled values first, then any "NNN מ"ר" that isn't about a plot, garden or balcony.
  var houseSize = firstMatch([
    /(?:שטח בנוי|גודל (?:ה)?(?:בית|דירה|נכס)|מ["״']ר בנוי(?:ים)?)\s*:?\s*\n?\s*(\d{2,4})/,
    /(\d{2,4})\s*מ["״']ר\s*בנוי/,
    /(?:built|living|house|interior)\s*(?:area|size)\s*:?\s*\n?\s*(\d{2,4})/i,
  ]);
  if (!houseSize) {
    var generic = [
      /(\d{2,4})\s*\n?\s*(?:מ["״']ר|מטר|מ׳ר)/g,
      /(?:מ["״']ר|גודל(?: במ["״']ר)?|שטח)\s*:?\s*\n?\s*(\d{2,4})/g,
      /(\d{2,4})\s*(?:sqm|sq\.?\s?m|m²|m2|square met(?:er|re)s?)\b/gi,
      /(?:size|area)\s*:?\s*\n?\s*(\d{2,4})/gi,
    ];
    for (var gi = 0; gi < generic.length && !houseSize; gi++) {
      var mm;
      while ((mm = generic[gi].exec(flat)) !== null) {
        // Only look at the same line: what the number is about is written next to it.
        var lineStart = flat.lastIndexOf('\n', mm.index) + 1;
        var lineEnd = flat.indexOf('\n', mm.index + mm[0].length);
        if (lineEnd < 0) lineEnd = flat.length;
        var around = flat.slice(Math.max(lineStart, mm.index - 25), Math.min(lineEnd, mm.index + mm[0].length + 8));
        if (!LAND_WORDS.test(around)) { houseSize = mm[1]; break; }
      }
    }
  }
  setIf('size', houseSize, 'text');
  setIf('floor', firstMatch([
    /קומה\s*:?\s*\n?\s*(\d{1,2}(?:\s*מתוך\s*\d{1,2})?|קרקע)/,
    /(\d{1,2})\s*\n\s*קומה/,
    /floor\s*:?\s*\n?\s*(\d{1,2}(?:\s*(?:of|\/)\s*\d{1,2})?|ground)/i,
    /(\d{1,2})(?:st|nd|rd|th)\s+floor/i,
  ]), 'text');

  // Phone: tel: links first, then Israeli/international-looking numbers in the text.
  var tel = doc.querySelector('a[href^="tel:"]');
  if (tel) setIf('phone', clean(decodeURIComponent(tel.getAttribute('href').slice(4))), 'link');
  var ph = flat.match(/(?:\+972[-\s]?|\b0)(?:5\d|[23489]|7\d)[-\s]?\d{3}[-\s]?\d{4}\b/);
  if (ph) setIf('phone', clean(ph[0]), 'text');

  var h1 = doc.querySelector('h1');
  if (h1) setIf('title', clean(h1.innerText || h1.textContent), 'h1');
  setIf('title', clean(doc.title), 'title');

  // Large images on the page (works in a real browser where image sizes are known).
  doc.querySelectorAll('img').forEach(function (img) {
    var w = img.naturalWidth || parseInt(img.getAttribute('width') || '0', 10);
    var h = img.naturalHeight || parseInt(img.getAttribute('height') || '0', 10);
    if (w >= 400 && h >= 250) addImage(img.currentSrc || img.src);
  });

  // ---------- tidy ----------
  if (out.description.length > 2000) out.description = out.description.slice(0, 2000) + '…';
  if (out.title.length > 120) out.title = out.title.slice(0, 120);
  out.images = out.images.slice(0, 20);
  out.url = location.href;
  return JSON.stringify(out);
})();
