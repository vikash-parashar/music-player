"""Create (if missing) and activate the one-time Play products listed in products.json.

Existing products are never changed: their state and India/US prices are printed so they can be
checked. Run by .github/workflows/play-products.yml with the PLAY_SERVICE_ACCOUNT_JSON secret.
"""
import json, os, sys
from decimal import Decimal
from google.oauth2 import service_account
from google.auth.transport.requests import AuthorizedSession

API = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications"
cfg = json.load(open(os.path.join(os.path.dirname(__file__), "products.json")))
pkg = cfg["packageName"]
creds = service_account.Credentials.from_service_account_info(
    json.loads(os.environ["PLAY_JSON"]), scopes=["https://www.googleapis.com/auth/androidpublisher"])
s = AuthorizedSession(creds)


def money(currency, amount):
    d = Decimal(amount)
    units = int(d)
    return {"currencyCode": currency, "units": str(units), "nanos": int((d - units) * 1_000_000_000)}


def show(p):
    for o in p.get("purchaseOptions", []):
        prices = {c["regionCode"]: c.get("price") for c in o.get("regionalPricingAndAvailabilityConfigs", [])}
        print(f"  option {o.get('purchaseOptionId')} state={o.get('state')} IN={prices.get('IN')} US={prices.get('US')}")


failed = False
for prod in cfg["products"]:
    pid, opt = prod["productId"], prod["purchaseOptionId"]
    r = s.get(f"{API}/{pkg}/oneTimeProducts/{pid}")
    if r.status_code == 200:
        print(f"{pid}: already exists, not changed")
        show(r.json())
        states = [o.get("state") for o in r.json().get("purchaseOptions", []) if o.get("purchaseOptionId") == opt]
        if states and states[0] == "ACTIVE":
            continue
    elif r.status_code == 404:
        conv = s.post(f"{API}/{pkg}/pricing:convertRegionPrices", json={"price": money("USD", prod["usd"])})
        if conv.status_code != 200:
            print(f"{pid}: price conversion failed {conv.status_code} {conv.text}"); failed = True; continue
        c = conv.json()
        regions = []
        for code, v in c["convertedRegionPrices"].items():
            price = money("INR", prod["inr"]) if code == "IN" else v["price"]
            regions.append({"regionCode": code, "price": price, "availability": "AVAILABLE"})
        other = c.get("convertedOtherRegionsPrice", {})
        body = {
            "packageName": pkg,
            "productId": pid,
            "listings": [{"languageCode": l, "title": t, "description": d} for l, (t, d) in prod["listings"].items()],
            "purchaseOptions": [{
                "purchaseOptionId": opt,
                "buyOption": {"legacyCompatible": True},
                "regionalPricingAndAvailabilityConfigs": regions,
                **({"newRegionsConfig": {"usdPrice": other["usdPrice"], "eurPrice": other["eurPrice"], "availability": "AVAILABLE"}}
                   if other.get("usdPrice") and other.get("eurPrice") else {}),
            }],
        }
        r = s.patch(f"{API}/{pkg}/onetimeproducts/{pid}", json=body, params={
            "allowMissing": "true", "updateMask": "listings,purchaseOptions",
            "regionsVersion.version": c["regionVersion"]["version"]})
        if r.status_code != 200:
            print(f"{pid}: create failed {r.status_code} {r.text}"); failed = True; continue
        print(f"{pid}: created ({len(regions)} regions, IN ₹{prod['inr']}, US ${prod['usd']})")
    else:
        print(f"{pid}: read failed {r.status_code} {r.text}"); failed = True; continue

    a = s.post(f"{API}/{pkg}/oneTimeProducts/{pid}/purchaseOptions:batchUpdateStates", json={"requests": [
        {"activatePurchaseOptionRequest": {"packageName": pkg, "productId": pid, "purchaseOptionId": opt}}]})
    if a.status_code != 200:
        print(f"{pid}: activate failed {a.status_code} {a.text}"); failed = True; continue
    print(f"{pid}: active")
    show(s.get(f"{API}/{pkg}/oneTimeProducts/{pid}").json())

sys.exit(1 if failed else 0)
