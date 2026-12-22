import { useEffect, useMemo, useRef, useState } from "react";
import { ChevronLeft, ChevronRight, Pause, Play } from "lucide-react";
import { gsap } from "gsap";
import { useGSAP } from "@gsap/react";
import { useTranslation } from "react-i18next";
import { RecommendationList } from "../RecommendationList/RecommendationList";
import "./RecommendationCarousel.css";

gsap.registerPlugin(useGSAP);

export function RecommendationCarousel({ recommendations, onSelect, onDismiss, itemsPerPage = 2, autoPlay = true, advanceByOne = false }) {
  const { t } = useTranslation();
  const rootRef = useRef(null);
  const pageRef = useRef(0);
  const requestedPageRef = useRef(0);
  const transitionRef = useRef(null);
  const pendingNavigationRef = useRef(null);
  const transitionIdRef = useRef(0);
  const swipeRef = useRef(null);
  const suppressClickRef = useRef(false);
  const [page, setPage] = useState(0);
  const [hovered, setHovered] = useState(false);
  const [focused, setFocused] = useState(false);
  const [dragging, setDragging] = useState(false);
  const [paused, setPaused] = useState(false);
  const [transition, setTransition] = useState(null);
  const reducedMotion = useReducedMotion();

  const pages = useMemo(() => {
    if (advanceByOne && recommendations.length > itemsPerPage) {
      return recommendations.map((_, start) => Array.from({ length: itemsPerPage }, (_, offset) =>
        recommendations[(start + offset) % recommendations.length]));
    }
    const result = [];
    for (let index = 0; index < recommendations.length; index += itemsPerPage) {
      result.push(recommendations.slice(index, index + itemsPerPage));
    }
    return result;
  }, [recommendations, itemsPerPage, advanceByOne]);

  const rotating = autoPlay && !paused && !hovered && !focused && !dragging && !reducedMotion && pages.length > 1;

  const normalizePage = (value) => {
    if (pages.length === 0) return 0;
    return (value + pages.length) % pages.length;
  };

  function navigateTo(targetPage, direction) {
    if (pages.length < 2) return;
    const normalizedTarget = normalizePage(targetPage);
    if (!transitionRef.current && normalizedTarget === pageRef.current) return;
    requestedPageRef.current = normalizedTarget;

    if (transitionRef.current) {
      pendingNavigationRef.current = { targetPage: normalizedTarget, direction };
      return;
    }

    const nextTransition = {
      id: ++transitionIdRef.current,
      fromPage: pageRef.current,
      toPage: normalizedTarget,
      direction
    };
    transitionRef.current = nextTransition;
    setTransition(nextTransition);
  }

  function stepPage(direction) {
    const start = advanceByOne ? (transitionRef.current?.toPage ?? pageRef.current) : requestedPageRef.current;
    navigateTo(start + direction, direction);
  }

  function beginSwipe(event) {
    suppressClickRef.current = false;
    const mouse = event.pointerType === "mouse";
    if (mouse && event.button !== 0) return;
    if (!event.isPrimary) {
      cancelSwipe();
      return;
    }
    if (pages.length < 2 || event.target.closest("dialog")) return;
    swipeRef.current = { id: event.pointerId, x: event.clientX, y: event.clientY, mouse };
    setDragging(true);
  }

  function trackSwipe(event) {
    const start = swipeRef.current;
    if (!start?.mouse || start.id !== event.pointerId) return;
    if (event.buttons === 0) {
      cancelSwipe();
      return;
    }
    if (Math.hypot(event.clientX - start.x, event.clientY - start.y) >= 8) start.moved = true;
  }

  function cancelSwipe() {
    swipeRef.current = null;
    setDragging(false);
  }

  function endSwipe(event) {
    const start = swipeRef.current;
    if (!start || start.id !== event.pointerId) return;
    cancelSwipe();
    const x = event.clientX - start.x;
    const y = event.clientY - start.y;
    if (start.mouse && (start.moved || Math.hypot(x, y) >= 8)) suppressClickRef.current = true;
    if (Math.abs(x) < 48 || Math.abs(x) <= Math.abs(y) * 1.25) return;
    suppressClickRef.current = true;
    stepPage(x < 0 ? 1 : -1);
  }

  function suppressSwipeClick(event) {
    if (!suppressClickRef.current || event.detail === 0) return;
    suppressClickRef.current = false;
    event.preventDefault();
    event.stopPropagation();
  }

  useEffect(() => {
    if (!dragging || !swipeRef.current?.mouse) return undefined;
    // Mouse capture is not implicit: also handle moves and release outside the carousel.
    window.addEventListener("pointermove", trackSwipe);
    window.addEventListener("pointerup", endSwipe, true);
    window.addEventListener("pointercancel", cancelSwipe);
    window.addEventListener("blur", cancelSwipe);
    return () => {
      window.removeEventListener("pointermove", trackSwipe);
      window.removeEventListener("pointerup", endSwipe, true);
      window.removeEventListener("pointercancel", cancelSwipe);
      window.removeEventListener("blur", cancelSwipe);
    };
  }, [dragging, pages.length]);

  useEffect(() => {
    if (pages.length === 0) {
      pageRef.current = 0;
      requestedPageRef.current = 0;
      setPage(0);
      return;
    }

    const validPage = Math.min(pageRef.current, pages.length - 1);
    pageRef.current = validPage;
    requestedPageRef.current = validPage;
    setPage(validPage);
  }, [pages.length]);

  useEffect(() => {
    if (!transition && pendingNavigationRef.current) {
      const pending = pendingNavigationRef.current;
      pendingNavigationRef.current = null;
      const frame = requestAnimationFrame(() => navigateTo(pending.targetPage, pending.direction));
      return () => cancelAnimationFrame(frame);
    }
    return undefined;
  }, [transition]);

  useEffect(() => {
    if (!rotating || transition) return undefined;
    const timeout = window.setTimeout(() => stepPage(1), 5000);
    return () => window.clearTimeout(timeout);
  }, [rotating, transition, page, pages.length]);

  useGSAP(() => {
    if (!transition) return undefined;

    const outgoingCards = gsap.utils.toArray("[data-carousel-layer='outgoing'] .recommendation-card");
    const incomingLayer = rootRef.current?.querySelector("[data-carousel-layer='incoming']");
    const incomingCards = gsap.utils.toArray("[data-carousel-layer='incoming'] .recommendation-card");
    const orderedOutgoing = transition.direction > 0 ? outgoingCards : [...outgoingCards].reverse();
    const orderedIncoming = transition.direction > 0 ? incomingCards : [...incomingCards].reverse();

    gsap.set(incomingLayer, { autoAlpha: 1 });

    const timeline = gsap.timeline({
      defaults: { ease: "power2.out" },
      onComplete: () => {
        pageRef.current = transition.toPage;
        setPage(transition.toPage);
        transitionRef.current = null;
        setTransition(null);
      }
    });

    if (advanceByOne) {
      const forward = transition.direction > 0;
      const exiting = forward ? outgoingCards[0] : outgoingCards.at(-1);
      const entering = forward ? incomingCards.at(-1) : incomingCards[0];
      const sharedOutgoing = forward ? outgoingCards.slice(1) : outgoingCards.slice(0, -1);
      const sharedIncoming = forward ? incomingCards.slice(0, -1) : incomingCards.slice(1);

      // Start each retained card at its previous position, including row changes on mobile.
      if (!reducedMotion) {
        sharedIncoming.forEach((card, index) => {
          const previous = sharedOutgoing[index].getBoundingClientRect();
          const next = card.getBoundingClientRect();
          gsap.set(card, { x: previous.left - next.left, y: previous.top - next.top });
        });
      }
      gsap.set(sharedOutgoing, { autoAlpha: 0 });
      gsap.set(entering, { autoAlpha: 0, xPercent: reducedMotion ? 0 : 100 * transition.direction });

      const duration = reducedMotion ? 0.14 : 0.42;
      timeline
        .to(exiting, { autoAlpha: 0, xPercent: reducedMotion ? 0 : -100 * transition.direction, duration }, 0)
        .to(sharedIncoming, { x: 0, y: 0, duration }, 0)
        .to(entering, { autoAlpha: 1, xPercent: 0, duration }, 0);
      return () => timeline.kill();
    }

    gsap.set(orderedIncoming, reducedMotion
      ? { autoAlpha: 0 }
      : { autoAlpha: 0, xPercent: 46 * transition.direction, scale: 0.94 });

    if (reducedMotion) {
      timeline
        .to(orderedOutgoing, { autoAlpha: 0, duration: 0.14 }, 0)
        .to(orderedIncoming, {
          autoAlpha: 1,
          duration: 0.14,
          clearProps: "opacity,visibility"
        }, 0.04);
    } else {
      timeline
        .to(orderedOutgoing, {
          autoAlpha: 0,
          xPercent: -34 * transition.direction,
          scale: 0.96,
          duration: 0.28,
          stagger: 0.05
        }, 0)
        .to(orderedIncoming, {
          autoAlpha: 1,
          xPercent: 0,
          scale: 1,
          duration: 0.4,
          stagger: 0.07,
          clearProps: "transform,opacity,visibility"
        }, 0.1);
    }

    return () => timeline.kill();
  }, { scope: rootRef, dependencies: [transition, reducedMotion, advanceByOne], revertOnUpdate: true });

  if (pages.length === 0) {
    return <RecommendationList recommendations={[]} />;
  }

  const visiblePage = pages[page] ?? pages[0];
  const outgoingPage = transition ? pages[transition.fromPage] : visiblePage;
  const incomingPage = transition ? pages[transition.toPage] : null;

  return (
    <div
      className="home-recommendation-carousel"
      ref={rootRef}
      onPointerEnter={event => { if (event.pointerType === "mouse") setHovered(true); }}
      onPointerLeave={event => { if (event.pointerType === "mouse") setHovered(false); }}
      onFocusCapture={event => setFocused(event.target.matches(":focus-visible") || Boolean(event.target.closest("dialog[open]")))}
      onBlurCapture={event => { if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false); }}
    >
      <div
        className={`home-carousel-viewport${pages.length > 1 ? " is-draggable" : ""}${dragging ? " is-dragging" : ""}`}
        aria-live={rotating ? "off" : "polite"}
        aria-atomic="true"
        onPointerDown={beginSwipe}
        onPointerMove={trackSwipe}
        onPointerUp={endSwipe}
        onPointerCancel={cancelSwipe}
        onLostPointerCapture={event => { if (swipeRef.current?.id === event.pointerId) cancelSwipe(); }}
        onDragStart={event => { if (pages.length > 1 && !event.target.closest("dialog")) event.preventDefault(); }}
        onClickCapture={suppressSwipeClick}
      >
        <div className="home-carousel-slide" data-carousel-layer="outgoing" aria-hidden={Boolean(transition)} inert={Boolean(transition)}>
          <RecommendationList recommendations={outgoingPage} onSelect={onSelect} onDismiss={onDismiss} />
        </div>
        {incomingPage && (
          <div className="home-carousel-slide home-carousel-slide-incoming" data-carousel-layer="incoming">
            <RecommendationList recommendations={incomingPage} onSelect={onSelect} onDismiss={onDismiss} />
          </div>
        )}
      </div>

      {pages.length > 1 && (
        <div className="home-carousel-controls" role="group" aria-label={t("home.recommendationCarousel")}>
          {autoPlay && !reducedMotion && <button type="button" className="home-carousel-playback" onClick={() => setPaused(value => !value)} aria-label={t(paused ? "home.resumeRecommendations" : "home.pauseRecommendations")}>
            {paused ? <Play size={16} /> : <Pause size={16} />}
          </button>}
          <button type="button" onClick={() => stepPage(-1)} aria-label={t("home.previousRecommendations")}>
            <ChevronLeft size={18} />
          </button>
          {!advanceByOne && pages.length <= 5 ? <div className="home-carousel-dots">
            {pages.map((_, index) => (
              <button
                type="button"
                className={index === requestedPageRef.current ? "active" : ""}
                key={index}
                onClick={() => navigateTo(index, index >= requestedPageRef.current ? 1 : -1)}
                aria-label={t("home.goToRecommendationPage", { page: index + 1 })}
                aria-current={index === requestedPageRef.current ? "page" : undefined}
              />
            ))}
          </div> : <span className="home-carousel-page" aria-live={rotating ? "off" : "polite"}>{t(advanceByOne ? "home.recommendationPosition" : "home.recommendationPage", { current: page + 1, total: pages.length })}</span>}
          <button type="button" onClick={() => stepPage(1)} aria-label={t("home.nextRecommendations")}>
            <ChevronRight size={18} />
          </button>
        </div>
      )}
    </div>
  );
}

function useReducedMotion() {
  const [reducedMotion, setReducedMotion] = useState(() => window.matchMedia("(prefers-reduced-motion: reduce)").matches);

  useEffect(() => {
    const query = window.matchMedia("(prefers-reduced-motion: reduce)");
    const updatePreference = (event) => setReducedMotion(event.matches);
    query.addEventListener("change", updatePreference);
    return () => query.removeEventListener("change", updatePreference);
  }, []);

  return reducedMotion;
}
