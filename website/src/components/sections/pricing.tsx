import { pricingRows } from "@/lib/showcase";
import { statusUpdated } from "@/lib/site";
import { Reveal } from "@/components/ui/reveal";
import { PlayButton } from "@/components/ui/play-button";

export function Pricing() {
  return (
    <section id="pricing" className="wrap section" aria-labelledby="pricing-title">
      <Reveal>
        <p className="eyebrow">Where each app stands on Google Play · {statusUpdated}</p>
      </Reveal>
      <Reveal>
        <h2 id="pricing-title" className="disp section-title">
          Pay once.
          <br />
          <em>Own it.</em>
        </h2>
      </Reveal>
      <Reveal className="tbl">
        <table>
          <thead>
            <tr>
              <th scope="col">App</th>
              <th scope="col">Status</th>
              <th scope="col">Price</th>
              <th scope="col">Google Play</th>
            </tr>
          </thead>
          <tbody>
            {pricingRows.map((r) => (
              <tr key={r.pkg}>
                <td>
                  <b>{r.name}</b>
                </td>
                <td>
                  <span className={`badge st-${r.status.tone}`}>{r.status.label}</span>
                </td>
                <td>{r.price}</td>
                <td>
                  <PlayButton pkg={r.pkg} name={r.name} live={r.status.tone === "live"} small />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </Reveal>
      <p className="fine-print">Prices are one-time Google Play purchases. No monthly fees. Apps in testing open to everyone after Google Play testing ends.</p>
    </section>
  );
}
