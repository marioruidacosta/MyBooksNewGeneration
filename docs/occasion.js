// The owl's dress for the time of year, as in the apps (web/src/brand/occasion.ts and the Android app's Occasion.kt;
// their tests share one table of dates). Swaps every <img data-seasonal> to the dressed owl.
(function () {
  var OCCASIONS = ['christmas', 'three-kings', 'carnival', 'easter', 'winter', 'spring', 'summer', 'autumn'];
  var SOUTHERN_PREFIXES = ['Australia/', 'Antarctica/', 'America/Argentina/'];
  var SOUTHERN_ZONES = [
    'Pacific/Auckland', 'Pacific/Chatham', 'Pacific/Fiji', 'Pacific/Tongatapu', 'Pacific/Noumea', 'Pacific/Port_Moresby',
    'Pacific/Efate', 'Pacific/Apia', 'Pacific/Tahiti', 'Pacific/Rarotonga', 'Pacific/Easter', 'Pacific/Norfolk',
    'America/Sao_Paulo', 'America/Bahia', 'America/Recife', 'America/Maceio', 'America/Fortaleza', 'America/Belem',
    'America/Manaus', 'America/Cuiaba', 'America/Campo_Grande', 'America/Porto_Velho', 'America/Rio_Branco',
    'America/Araguaina', 'America/Santarem', 'America/Noronha', 'America/Eirunepe', 'America/Buenos_Aires',
    'America/Santiago', 'America/Punta_Arenas', 'America/Montevideo', 'America/Asuncion', 'America/La_Paz', 'America/Lima',
    'Africa/Johannesburg', 'Africa/Maputo', 'Africa/Harare', 'Africa/Lusaka', 'Africa/Windhoek', 'Africa/Gaborone',
    'Africa/Maseru', 'Africa/Mbabane', 'Africa/Blantyre', 'Africa/Lubumbashi', 'Africa/Luanda', 'Africa/Dar_es_Salaam',
    'Africa/Kinshasa', 'Africa/Bujumbura', 'Africa/Kigali', 'Indian/Mauritius', 'Indian/Reunion', 'Indian/Antananarivo',
    'Indian/Mayotte', 'Indian/Comoro', 'Atlantic/Stanley', 'Atlantic/South_Georgia', 'Atlantic/St_Helena'
  ];

  function isSouthernTimeZone(zone) {
    return SOUTHERN_ZONES.indexOf(zone) >= 0 || SOUTHERN_PREFIXES.some(function (p) { return zone.indexOf(p) === 0; });
  }

  function easterSunday(year) {
    var a = year % 19, b = Math.floor(year / 100), c = year % 100;
    var d = Math.floor(b / 4), e = b % 4, f = Math.floor((b + 8) / 25), g = Math.floor((b - f + 1) / 3);
    var h = (19 * a + b - d - g + 15) % 30, i = Math.floor(c / 4), k = c % 4;
    var l = (32 + 2 * e + 2 * i - h - k) % 7, m = Math.floor((a + 11 * h + 22 * l) / 451);
    var n = h + l - 7 * m + 114;
    return { month: Math.floor(n / 31), day: (n % 31) + 1 };
  }

  function occasionOn(date, southern) {
    var year = date.getFullYear(), month = date.getMonth() + 1, day = date.getDate();
    if (month === 12) return 'christmas';
    if (month === 1 && day <= 6) return 'three-kings';
    var dayNumber = function (mo, d) { return Date.UTC(year, mo - 1, d) / 86400000; };
    var easter = easterSunday(year);
    var fromEaster = dayNumber(month, day) - dayNumber(easter.month, easter.day);
    if (fromEaster >= -50 && fromEaster <= -47) return 'carnival';
    if (fromEaster >= -2 && fromEaster <= 1) return 'easter';
    var season = Math.floor((month % 12) / 3);
    return ['winter', 'spring', 'summer', 'autumn'][southern ? (season + 2) % 4 : season];
  }

  globalThis.libravioOccasion = {
    OCCASIONS: OCCASIONS, SOUTHERN_PREFIXES: SOUTHERN_PREFIXES, SOUTHERN_ZONES: SOUTHERN_ZONES,
    isSouthernTimeZone: isSouthernTimeZone, easterSunday: easterSunday, occasionOn: occasionOn
  };

  if (typeof document === 'undefined') return;
  var zone = '';
  try { zone = Intl.DateTimeFormat().resolvedOptions().timeZone || ''; } catch (e) { /* the north's seasons */ }
  var occasion = occasionOn(new Date(), isSouthernTimeZone(zone));
  var owls = document.querySelectorAll('img[data-seasonal]');
  for (var j = 0; j < owls.length; j++) owls[j].src = 'owl-face-' + occasion + '.svg';
})();
