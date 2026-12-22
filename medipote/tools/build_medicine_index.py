#!/usr/bin/env python3
"""Builds src/main/assets/meds.dat: every medicine on sale in France (name + active substances), to search by name or molecule.

Source: Base de données publique des médicaments (ANSM, HAS, UNCAM), Licence Ouverte 2.0 (Etalab).
  https://base-donnees-publique.medicaments.gouv.fr/telechargement
Usage: python3 tools/build_medicine_index.py CIS_bdpm.txt CIS_CIP_bdpm.txt CIS_COMPO_bdpm.txt [date]
One line per medicine: name TAB substances separated by ";" (gzip). Homeopathy is left out.
"""
import gzip
import sys


def lines(path):
    raw = open(path, "rb").read()
    try:
        text = raw.decode("utf-8")
    except UnicodeDecodeError:
        text = raw.decode("cp1252")
    return text.splitlines()


def main(cis_path, cip_path, compo_path, date):
    names = {}
    for line in lines(cis_path):
        c = line.rstrip("\n").split("\t")
        # 0 CIS, 1 name, 3 route, 4 authorisation status, 5 procedure ("Enreg homéo" = homeopathy)
        if len(c) > 6 and c[4].strip().lower() == "autorisation active" and "homéo" not in c[5].lower() and "homeo" not in c[5].lower():
            names[c[0]] = " ".join(c[1].split())
    on_sale = set()
    for line in lines(cip_path):
        c = line.rstrip("\n").split("\t")
        if len(c) > 6 and c[3].strip().lower() == "présentation active" and "commercialisation" in c[4].lower() and "arrêt" not in c[4].lower():
            on_sale.add(c[0])
    subs = {}
    for line in lines(compo_path):
        c = line.rstrip("\n").split("\t")
        # 0 CIS, 2 substance code, 3 substance name, 6 nature (SA = active substance, FT = therapeutic fraction)
        if len(c) > 6 and c[6].strip() == "SA" and c[0] in names:
            name = " ".join(c[3].split()).lower()
            lst = subs.setdefault(c[0], [])
            if name and name not in lst:
                lst.append(name)
    rows = sorted({(names[cis], ";".join(subs.get(cis, []))) for cis in names if cis in on_sale})
    out = "src/main/assets/meds.dat"
    with gzip.open(out, "wt", encoding="utf-8", compresslevel=9) as g:
        g.write(f"# BDPM {date} - Licence Ouverte 2.0 - {len(rows)} medicaments\n")
        for name, sa in rows:
            g.write(f"{name}\t{sa}\n")
    print(len(rows), "medicines ->", out)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4] if len(sys.argv) > 4 else "")
