// Country metadata & emergency/crisis helpline lookup for Cloudflare edge `request.cf.country`.
// Zero third-party IP services and zero IP logging/storage.

export interface RegionInfo {
  countryCode: string;
  countryName: string;
  emergencyNumber: string;
  emergencyLabel: string;
  altEmergencyNumber: string;
  altEmergencyLabel: string;
  crisisNumber: string;
  crisisLabel: string;
  accessHint: string;
}

type RawRegion = {
  countryName: string;
  emergencyNumber: string;
  emergencyLabel?: string;
  altEmergencyNumber: string;
  altEmergencyLabel?: string;
  crisisNumber?: string;
  crisisLabel?: string;
  accessHint: string;
};

const REGION_MAP: Record<string, RawRegion> = {
  IN: {
    countryName: "India",
    emergencyNumber: "112",
    emergencyLabel: "National Emergency",
    altEmergencyNumber: "108",
    altEmergencyLabel: "Ambulance / Medical Emergency",
    crisisNumber: "14416",
    crisisLabel: "Tele-MANAS Mental Health (24/7)",
    accessHint: "Reference generic options (e.g., Jan Aushadhi / PHC / CHC public clinics) when cost-conscious, and 112 / 108 for emergencies.",
  },
  US: {
    countryName: "United States",
    emergencyNumber: "911",
    emergencyLabel: "Emergency Services",
    altEmergencyNumber: "988",
    altEmergencyLabel: "Suicide & Crisis Lifeline",
    crisisNumber: "988",
    crisisLabel: "Suicide & Crisis Lifeline (24/7)",
    accessHint: "Reference community clinics / FQHCs and generic prescriptions when cost-conscious, and 911 (988 for crisis) for emergencies.",
  },
  CA: {
    countryName: "Canada",
    emergencyNumber: "911",
    emergencyLabel: "Emergency Services",
    altEmergencyNumber: "811",
    altEmergencyLabel: "Health Advice Nurse Line",
    crisisNumber: "988",
    crisisLabel: "Suicide Crisis Helpline (24/7)",
    accessHint: "Reference provincial nurse lines (e.g., 811), walk-in clinics, and 911 for emergencies.",
  },
  GB: {
    countryName: "United Kingdom",
    emergencyNumber: "999",
    emergencyLabel: "Emergency Services",
    altEmergencyNumber: "111",
    altEmergencyLabel: "NHS Urgent Advice",
    crisisNumber: "116123",
    crisisLabel: "Samaritans Crisis Support (24/7)",
    accessHint: "Reference NHS 111 / GP / pharmacy-first services and 999 for life-threatening emergencies.",
  },
  AU: {
    countryName: "Australia",
    emergencyNumber: "000",
    emergencyLabel: "Emergency Services",
    altEmergencyNumber: "112",
    altEmergencyLabel: "Mobile Emergency",
    crisisNumber: "131114",
    crisisLabel: "Lifeline Crisis Support (24/7)",
    accessHint: "Reference bulk-billed GPs / Healthdirect and 000 for emergencies.",
  },
  NZ: {
    countryName: "New Zealand",
    emergencyNumber: "111",
    emergencyLabel: "Emergency Services",
    altEmergencyNumber: "112",
    altEmergencyLabel: "Mobile Emergency",
    crisisNumber: "1737",
    crisisLabel: "Need to Talk? Crisis Line (24/7)",
    accessHint: "Reference local GP / Healthline and 111 for emergencies.",
  },
  DE: { countryName: "Germany", emergencyNumber: "112", altEmergencyNumber: "116117", altEmergencyLabel: "On-Call Medical Line", crisisNumber: "08001110111", crisisLabel: "TelefonSeelsorge (24/7)", accessHint: "Reference Hausarzt / 116 117 on-call care and 112 for emergencies." },
  FR: { countryName: "France", emergencyNumber: "112", altEmergencyNumber: "15", altEmergencyLabel: "SAMU Medical Emergency", crisisNumber: "3114", crisisLabel: "Crisis Prevention Line (24/7)", accessHint: "Reference médecin traitant / local pharmacy and 15 / 112 for emergencies." },
  ES: { countryName: "Spain", emergencyNumber: "112", altEmergencyNumber: "061", altEmergencyLabel: "Medical Emergency", crisisNumber: "024", crisisLabel: "Crisis Support Line (24/7)", accessHint: "Reference Centro de Salud / pharmacy and 112 for emergencies." },
  IT: { countryName: "Italy", emergencyNumber: "112", altEmergencyNumber: "118", altEmergencyLabel: "Medical Emergency", crisisNumber: "800860022", crisisLabel: "Telefono Amico", accessHint: "Reference Guardia Medica / local pharmacy and 112 for emergencies." },
  NL: { countryName: "Netherlands", emergencyNumber: "112", altEmergencyNumber: "112", crisisNumber: "113", crisisLabel: "113 Suicide Prevention (24/7)", accessHint: "Reference huisarts (GP) and 112 for emergencies." },
  SE: { countryName: "Sweden", emergencyNumber: "112", altEmergencyNumber: "1177", altEmergencyLabel: "Healthcare Advice", accessHint: "Reference vårdcentral / 1177 guidance and 112 for emergencies." },
  NO: { countryName: "Norway", emergencyNumber: "113", emergencyLabel: "Medical Emergency", altEmergencyNumber: "112", accessHint: "Reference legevakt / GP and 113 / 112 for emergencies." },
  CH: { countryName: "Switzerland", emergencyNumber: "144", emergencyLabel: "Medical Emergency", altEmergencyNumber: "112", crisisNumber: "143", crisisLabel: "Die Dargebotene Hand", accessHint: "Reference local pharmacy / GP and 144 for emergencies." },
  IE: { countryName: "Ireland", emergencyNumber: "999", altEmergencyNumber: "112", crisisNumber: "116123", crisisLabel: "Samaritans (24/7)", accessHint: "Reference local GP / pharmacist and 999 / 112 for emergencies." },
  AE: { countryName: "United Arab Emirates", emergencyNumber: "998", emergencyLabel: "Ambulance", altEmergencyNumber: "999", altEmergencyLabel: "Police / Emergency", accessHint: "Reference licensed clinics / DHA/MOHAP services and 998 / 999 for emergencies." },
  SA: { countryName: "Saudi Arabia", emergencyNumber: "997", emergencyLabel: "Red Crescent Ambulance", altEmergencyNumber: "911", accessHint: "Reference primary care centers / 937 helpline and 997 / 911 for emergencies." },
  SG: { countryName: "Singapore", emergencyNumber: "995", emergencyLabel: "Emergency Ambulance", altEmergencyNumber: "112", crisisNumber: "1767", crisisLabel: "Samaritans of Singapore (24/7)", accessHint: "Reference polyclinics / CHAS GP clinics and 995 for emergencies." },
  MY: { countryName: "Malaysia", emergencyNumber: "999", altEmergencyNumber: "112", accessHint: "Reference Klinik Kesihatan / local pharmacy and 999 for emergencies." },
  PH: { countryName: "Philippines", emergencyNumber: "911", altEmergencyNumber: "112", accessHint: "Reference Barangay Health Stations / public clinics and 911 for emergencies." },
  ID: { countryName: "Indonesia", emergencyNumber: "112", altEmergencyNumber: "119", altEmergencyLabel: "Medical Emergency", accessHint: "Reference Puskesmas public clinics and 112 / 119 for emergencies." },
  TH: { countryName: "Thailand", emergencyNumber: "1669", emergencyLabel: "Medical Emergency", altEmergencyNumber: "191", accessHint: "Reference local public hospital / clinic and 1669 for emergencies." },
  PK: { countryName: "Pakistan", emergencyNumber: "1122", emergencyLabel: "Rescue Ambulance", altEmergencyNumber: "115", altEmergencyLabel: "Edhi Ambulance", accessHint: "Reference BHUs / public hospitals and 1122 / 115 for emergencies." },
  BD: { countryName: "Bangladesh", emergencyNumber: "999", altEmergencyNumber: "16263", altEmergencyLabel: "Health Advice Line", accessHint: "Reference Upazila / community clinics and 999 for emergencies." },
  NP: { countryName: "Nepal", emergencyNumber: "102", emergencyLabel: "Ambulance", altEmergencyNumber: "100", accessHint: "Reference health posts / district hospitals and 102 for emergencies." },
  LK: { countryName: "Sri Lanka", emergencyNumber: "1990", emergencyLabel: "Suwa Seriya Ambulance", altEmergencyNumber: "110", accessHint: "Reference public outpatient clinics and 1990 Suwa Seriya for emergencies." },
  ZA: { countryName: "South Africa", emergencyNumber: "10177", emergencyLabel: "Ambulance", altEmergencyNumber: "112", accessHint: "Reference public clinics / CHCs and 10177 / 112 for emergencies." },
  KE: { countryName: "Kenya", emergencyNumber: "999", altEmergencyNumber: "112", accessHint: "Reference county public clinics / dispensaries and 999 / 112 for emergencies." },
  NG: { countryName: "Nigeria", emergencyNumber: "112", altEmergencyNumber: "199", accessHint: "Reference primary health centres and 112 for emergencies." },
  EG: { countryName: "Egypt", emergencyNumber: "123", emergencyLabel: "Ambulance", altEmergencyNumber: "112", accessHint: "Reference public health units / pharmacies and 123 for emergencies." },
  BR: { countryName: "Brazil", emergencyNumber: "192", emergencyLabel: "SAMU Ambulance", altEmergencyNumber: "193", crisisNumber: "188", crisisLabel: "CVV Emotional Support (24/7)", accessHint: "Reference SUS / UBS public clinics and SAMU 192 for emergencies." },
  MX: { countryName: "Mexico", emergencyNumber: "911", altEmergencyNumber: "112", crisisNumber: "8009112000", crisisLabel: "Línea de la Vida (24/7)", accessHint: "Reference public clinics / licensed pharmacies and 911 for emergencies." },
  AR: { countryName: "Argentina", emergencyNumber: "107", emergencyLabel: "SAME Ambulance", altEmergencyNumber: "911", accessHint: "Reference public health centers (CAPS) and 107 / 911 for emergencies." },
  JP: { countryName: "Japan", emergencyNumber: "119", emergencyLabel: "Ambulance / Fire", altEmergencyNumber: "112", accessHint: "Reference local clinics / #7119 nurse line and 119 for emergencies." },
  KR: { countryName: "South Korea", emergencyNumber: "119", emergencyLabel: "Emergency Ambulance", altEmergencyNumber: "112", accessHint: "Reference local clinics / public health centers and 119 for emergencies." },
};

export function resolveRegion(rawCountryCode?: string | null): RegionInfo {
  const code = (rawCountryCode ?? "").trim().toUpperCase();
  if (code && code !== "XX" && code !== "T1" && REGION_MAP[code]) {
    const r = REGION_MAP[code];
    return {
      countryCode: code,
      countryName: r.countryName,
      emergencyNumber: r.emergencyNumber,
      emergencyLabel: r.emergencyLabel ?? "Emergency Services",
      altEmergencyNumber: r.altEmergencyNumber,
      altEmergencyLabel: r.altEmergencyLabel ?? "Alternative Emergency Line",
      crisisNumber: r.crisisNumber ?? "",
      crisisLabel: r.crisisLabel ?? "Confidential Crisis Directory: findahelpline.com",
      accessHint: r.accessHint,
    };
  }
  return {
    countryCode: code && code.length === 2 && code !== "XX" ? code : "GLOBAL",
    countryName: code && code.length === 2 && code !== "XX" ? code : "Global",
    emergencyNumber: "112",
    emergencyLabel: "International Emergency",
    altEmergencyNumber: "911",
    altEmergencyLabel: "US / Regional Emergency",
    crisisNumber: "",
    crisisLabel: "Confidential Crisis Directory: findahelpline.com",
    accessHint: "Reference affordable generic options and public/low-cost clinics; cite local emergency numbers (112/911).",
  };
}

export function detectRegionFromRequest(request: Request): RegionInfo {
  const cf = (request as Request & { cf?: { country?: string } }).cf;
  const headerCountry = request.headers.get("CF-IPCountry");
  return resolveRegion(cf?.country ?? headerCountry);
}
