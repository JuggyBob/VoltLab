import { useCallback, useEffect, useRef, useState } from "react";

export interface Slide {
  img: string;
  alt: string;
  label: string;
  title: string;
  text: string;
}

interface Props {
  slides: Slide[];
}

function Phone({ img, alt }: { img: string; alt: string }) {
  return (
    <div className="phone film-phone">
      <span className="side-btn power" />
      <span className="side-btn vol" />
      <span className="side-btn left" />
      <div className="phone-screen">
        <img src={img} alt={alt} loading="lazy" draggable={false} />
      </div>
    </div>
  );
}

export default function ScreenshotRail({ slides }: Props) {
  const railRef = useRef<HTMLDivElement>(null);
  const cardRefs = useRef<Array<HTMLElement | null>>([]);
  const lockRef = useRef(false);
  const settleTimer = useRef<number | undefined>(undefined);
  const [active, setActive] = useState(0);

  // The button index is authoritative: set the slide immediately, then
  // scroll to it under a lock so scroll-derived recompute cannot fight it.
  const goTo = useCallback(
    (index: number) => {
      const rail = railRef.current;
      const count = slides.length;
      const target = ((index % count) + count) % count;
      setActive(target);
      const el = cardRefs.current[target];
      if (!rail || !el) return;
      lockRef.current = true;
      const left = el.offsetLeft - 12;
      rail.scrollTo({ left, behavior: "smooth" });
      window.clearTimeout(settleTimer.current);
      settleTimer.current = window.setTimeout(() => {
        lockRef.current = false;
      }, 750);
    },
    [slides.length],
  );

  const nearestFromScroll = useCallback(() => {
    const rail = railRef.current;
    if (!rail || lockRef.current) return;
    const threshold = rail.scrollLeft + 24;
    let best = 0;
    let bestDist = Infinity;
    cardRefs.current.forEach((el, i) => {
      if (!el) return;
      const dist = Math.abs(el.offsetLeft - threshold);
      if (dist < bestDist) {
        bestDist = dist;
        best = i;
      }
    });
    setActive(best);
  }, []);

  useEffect(() => {
    const rail = railRef.current;
    if (!rail) return;
    let debounce: number | undefined;
    const onScroll = () => {
      if (lockRef.current) return;
      window.clearTimeout(debounce);
      debounce = window.setTimeout(nearestFromScroll, 140);
    };
    rail.addEventListener("scroll", onScroll, { passive: true });
    // Drag to scroll (mouse only; touch keeps native scrolling)
    let downX = 0;
    let startLeft = 0;
    let dragging = false;
    const onDown = (e: PointerEvent) => {
      if (e.pointerType !== "mouse") return;
      dragging = true;
      downX = e.clientX;
      startLeft = rail.scrollLeft;
      rail.classList.add("dragging");
    };
    const onMove = (e: PointerEvent) => {
      if (!dragging) return;
      rail.scrollLeft = startLeft - (e.clientX - downX);
    };
    const onUp = () => {
      if (!dragging) return;
      dragging = false;
      rail.classList.remove("dragging");
      nearestFromScroll();
    };
    rail.addEventListener("pointerdown", onDown);
    window.addEventListener("pointermove", onMove);
    window.addEventListener("pointerup", onUp);
    return () => {
      rail.removeEventListener("scroll", onScroll);
      rail.removeEventListener("pointerdown", onDown);
      window.removeEventListener("pointermove", onMove);
      window.removeEventListener("pointerup", onUp);
      window.clearTimeout(debounce);
      window.clearTimeout(settleTimer.current);
    };
  }, [nearestFromScroll]);

  const slide = slides[active];

  return (
    <div>
      <div className="filmstrip" ref={railRef} aria-label="VoltLab screenshots">
        {slides.map((s, i) => (
          <figure
            key={s.img}
            ref={(el) => {
              cardRefs.current[i] = el;
            }}
            className={"film-card" + (i === active ? " active" : "")}
          >
            <Phone img={s.img} alt={i === active ? s.alt : ""} />
            <figcaption>{s.label}</figcaption>
          </figure>
        ))}
      </div>
      <div className="film-controls">
        <button
          type="button"
          className="film-nav"
          aria-label="Previous screenshot"
          onClick={() => goTo(active - 1)}
        >
          &#8592;
        </button>
        <div className="film-caption" aria-live="polite">
          <h3>{slide.title}</h3>
          <p>{slide.text}</p>
        </div>
        <button
          type="button"
          className="film-nav"
          aria-label="Next screenshot"
          onClick={() => goTo(active + 1)}
        >
          &#8594;
        </button>
      </div>
    </div>
  );
}