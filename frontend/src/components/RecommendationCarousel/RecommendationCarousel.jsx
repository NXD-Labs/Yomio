import { useEffect, useMemo, useRef, useState } from "react";
import { ChevronLeft, ChevronRight, ChevronsLeft, ChevronsRight, Pause, Play } from "lucide-react";
import { gsap } from "gsap";
import { useGSAP } from "@gsap/react";
import { useTranslation } from "react-i18next";
import { visiblePages } from "../CatalogPagination/CatalogPagination";
import { RecommendationList } from "../RecommendationList/RecommendationList";
import "./RecommendationCarousel.css";

gsap.registerPlugin(useGSAP);

export function RecommendationCarousel({ recommendations, onSelect, onDismiss, itemsPerPage = 2, autoPlay = true, autoPlayIntervalMs = 5000, advanceByOne = false, respectReducedMotion = true }) {
  const { t } = useTranslation();
  const rootRef = useRef(null);
  const pageRef = useRef(0);
  const requestedPageRef = useRef(0);
  const nextAutoAtRef = useRef(null);
  const transitionRef = useRef(null);
  const pendingNavigationRef = useRef(null);
  const transitionIdRef = useRef(0);
  const swipeRef = useRef(null);
  const dragPreviewRef = useRef(null);
  const dragAnimationRef = useRef(null);
  const suppressClickRef = useRef(false);

  const [page, setPage] = useState(0);
  const [loadedEdgeCovers, setLoadedEdgeCovers] = useState(() => new Set());
  const [hovered, setHovered] = useState(false);
  const [focused, setFocused] = useState(false);
  const [dragging, setDragging] = useState(false);
  const [paused, setPaused] = useState(false);
  const [transition, setTransition] = useState(null);
  const [pageVisible, setPageVisible] = useState(() => !document.hidden);
  const systemReducedMotion = useReducedMotion();
  const reducedMotion = respectReducedMotion && systemReducedMotion;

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

  const rotating = autoPlay && pageVisible && !paused && !hovered && !focused && !dragging && !reducedMotion && pages.length > 1;

  useEffect(() => {
    function updateVisibility() {
      nextAutoAtRef.current = null;
      setPageVisible(!document.hidden);
    }
    document.addEventListener("visibilitychange", updateVisibility);
    return () => document.removeEventListener("visibilitychange", updateVisibility);
  }, []);

  const normalizePage = (value) => {
    if (pages.length === 0) return 0;
    return (value + pages.length) % pages.length;
  };

  function navigateTo(targetPage, direction, automatic = false) {
    if (pages.length < 2) return;
    if (!automatic) nextAutoAtRef.current = null;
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

  function stepPage(direction, automatic = false) {
    const start = advanceByOne ? (transitionRef.current?.toPage ?? pageRef.current) : requestedPageRef.current;
    navigateTo(start + direction, direction, automatic);
  }

  function updateEdgeCover(cover, loaded) {
    setLoadedEdgeCovers(previous => {
      if (previous.has(cover) === loaded) return previous;
      const next = new Set(previous);
      if (loaded) next.add(cover);
      else next.delete(cover);
      return next;
    });
  }

  function selectPosition(target) {
    const start = transitionRef.current?.toPage ?? pageRef.current;
    const forwardDistance = normalizePage(target - start);
    navigateTo(target, forwardDistance <= pages.length / 2 ? 1 : -1);
  }

  function finishTransition(current, commit = true) {
    if (transitionRef.current?.id !== current.id) return;
    const nextPage = commit ? current.toPage : current.fromPage;
    pageRef.current = nextPage;
    requestedPageRef.current = nextPage;
    setPage(nextPage);
    transitionRef.current = null;
    dragPreviewRef.current = null;
    setTransition(null);
  }

  function settleDrag(current, commit) {
    const preview = dragPreviewRef.current;
    if (preview?.id !== current.id) return;
    preview.commit = commit;
    const animation = dragAnimationRef.current;
    if (animation?.id !== current.id || animation.settle) return;
    const destination = commit ? animation.timeline.duration() : 0;
    const distance = Math.abs(destination - animation.timeline.time());
    if (distance < 0.001) {
      finishTransition(current, commit);
      return;
    }
    animation.settle = animation.timeline.tweenTo(destination, {
      duration: Math.max(0.18, distance * 0.85),
      ease: "power3.out",
      onComplete: () => finishTransition(current, commit)
    });
  }

  function updateDragPreview(start, x, y) {
    if (!advanceByOne || reducedMotion) return;
    const horizontal = Math.abs(x) >= 8 && Math.abs(x) > Math.abs(y) * 1.25;
    let current = transitionRef.current;
    if (current && !current.interactive) return;
    if (!horizontal && !current) return;
    const direction = horizontal ? (x < 0 ? 1 : -1) : current.direction;
    if (!current || current.direction !== direction) {
      current = {
        id: ++transitionIdRef.current,
        fromPage: pageRef.current,
        toPage: normalizePage(pageRef.current + direction),
        direction,
        interactive: true
      };
      transitionRef.current = current;
      requestedPageRef.current = current.toPage;
      dragPreviewRef.current = { id: current.id, progress: 0, commit: null };
      setTransition(current);
    }
    const preview = dragPreviewRef.current;
    preview.progress = horizontal ? Math.min(1, Math.abs(x) / start.stride) : 0;
    const animation = dragAnimationRef.current;
    if (animation?.id === current.id) animation.timeline.progress(preview.progress, true);
  }

  function beginSwipe(event) {
    suppressClickRef.current = false;
    const mouse = event.pointerType === "mouse";
    if (mouse && event.button !== 0) return;
    if (!event.isPrimary) {
      cancelSwipe();
      return;
    }
    if (pages.length < 2 || event.target.closest("dialog") || (advanceByOne && transitionRef.current)) return;
    const cards = rootRef.current.querySelectorAll("[data-carousel-layer='outgoing'] .recommendation-card");
    const first = cards[0].getBoundingClientRect();
    const second = cards[1]?.getBoundingClientRect();
    const stride = second ? Math.abs(second.left - first.left) || first.width : first.width;
    swipeRef.current = { id: event.pointerId, x: event.clientX, y: event.clientY, mouse, stride };
    setDragging(true);
  }

  function trackSwipe(event) {
    const start = swipeRef.current;
    if (!start || start.id !== event.pointerId) return;
    if (start.mouse && event.buttons === 0) {
      cancelSwipe();
      return;
    }
    const x = event.clientX - start.x;
    const y = event.clientY - start.y;
    if (Math.hypot(x, y) >= 8) start.moved = true;
    updateDragPreview(start, x, y);
  }

  function cancelSwipe() {
    if (!swipeRef.current) return;
    swipeRef.current = null;
    setDragging(false);
    const current = transitionRef.current;
    if (current?.interactive) settleDrag(current, false);
  }

  function endSwipe(event) {
    const start = swipeRef.current;
    if (!start || start.id !== event.pointerId) return;
    const x = event.clientX - start.x;
    const y = event.clientY - start.y;
    const shouldAdvance = Math.abs(x) >= 48 && Math.abs(x) > Math.abs(y) * 1.25;
    if (start.moved || Math.hypot(x, y) >= 8) suppressClickRef.current = true;
    updateDragPreview(start, x, y);
    swipeRef.current = null;
    setDragging(false);
    const current = transitionRef.current;
    if (current?.interactive) settleDrag(current, shouldAdvance);
    else if (shouldAdvance) stepPage(x < 0 ? 1 : -1);
  }

  function suppressSwipeClick(event) {
    if (!suppressClickRef.current || event.detail === 0) return;
    suppressClickRef.current = false;
    event.preventDefault();
    event.stopPropagation();
  }

  useEffect(() => {
    if (!dragging) return undefined;
    // Continue tracking a gesture even outside the carousel.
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
  }, [dragging, pages.length, advanceByOne, reducedMotion]);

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
    if (!rotating) {
      nextAutoAtRef.current = null;
      return undefined;
    }
    if (transition) return undefined;
    const now = performance.now();
    const nextAt = nextAutoAtRef.current ?? now + autoPlayIntervalMs;
    const timeout = window.setTimeout(() => {
      nextAutoAtRef.current = performance.now() + autoPlayIntervalMs;
      stepPage(1, true);
    }, Math.max(0, nextAt - now));
    return () => window.clearTimeout(timeout);
  }, [rotating, transition, page, pages.length, autoPlayIntervalMs]);

  useGSAP(() => {
    if (!transition) return undefined;

    const outgoingCards = gsap.utils.toArray("[data-carousel-layer='outgoing'] .recommendation-card");
    const incomingLayer = rootRef.current?.querySelector("[data-carousel-layer='incoming']");
    const incomingCards = gsap.utils.toArray("[data-carousel-layer='incoming'] .recommendation-card");
    const orderedOutgoing = transition.direction > 0 ? outgoingCards : [...outgoingCards].reverse();
    const orderedIncoming = transition.direction > 0 ? incomingCards : [...incomingCards].reverse();

    gsap.set(incomingLayer, { autoAlpha: 1 });

    const timeline = gsap.timeline({
      paused: Boolean(transition.interactive),
      defaults: { ease: transition.interactive ? "none" : "power2.inOut" },
      onComplete: transition.interactive ? undefined : () => finishTransition(transition)
    });

    const first = outgoingCards[0].getBoundingClientRect();
    const second = outgoingCards[1]?.getBoundingClientRect();
    const stride = second ? Math.abs(second.left - first.left) || first.width : first.width;

    function animateEdges(duration) {
      if (reducedMotion) return;
      const current = gsap.utils.toArray(".home-carousel-edge-current").filter(edge => edge.getBoundingClientRect().width > 0);
      if (current.length === 0) return;
      const replacements = current.map(edge => edge.nextElementSibling);
      const distance = stride * transition.direction;
      gsap.set(replacements, { x: distance, autoAlpha: 0 });
      timeline
        .to(current, { x: -distance, autoAlpha: 0, duration }, 0)
        .to(replacements, { x: 0, autoAlpha: 1, duration }, 0);
    }

    const adjacent = advanceByOne && normalizePage(transition.fromPage + transition.direction) === transition.toPage;
    if (adjacent) {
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
      gsap.set(entering, { autoAlpha: 0, x: reducedMotion ? 0 : stride * transition.direction });

      const duration = reducedMotion ? 0.14 : 0.54;
      timeline
        .to(exiting, { autoAlpha: 0, x: reducedMotion ? 0 : -stride * transition.direction, duration }, 0)
        .to(sharedIncoming, { x: 0, y: 0, duration }, 0)
        .to(entering, { autoAlpha: 1, x: 0, duration }, 0);
      animateEdges(duration);
      if (transition.interactive) {
        const animation = { id: transition.id, timeline, settle: null };
        dragAnimationRef.current = animation;
        const preview = dragPreviewRef.current;
        timeline.progress(preview.progress, true);
        if (preview.commit !== null) settleDrag(transition, preview.commit);
        return () => {
          animation.settle?.kill();
          timeline.kill();
          if (dragAnimationRef.current?.id === transition.id) dragAnimationRef.current = null;
        };
      }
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
          duration: 0.36,
          stagger: 0.045
        }, 0)
        .to(orderedIncoming, {
          autoAlpha: 1,
          xPercent: 0,
          scale: 1,
          duration: 0.52,
          stagger: 0.045,
          clearProps: "transform,opacity,visibility"
        }, 0.08);
    }

    animateEdges(timeline.duration());
    return () => timeline.kill();
  }, { scope: rootRef, dependencies: [transition, reducedMotion, advanceByOne], revertOnUpdate: true });

  if (pages.length === 0) {
    return <RecommendationList recommendations={[]} />;
  }

  const visiblePage = pages[page] ?? pages[0];
  const outgoingPage = transition ? pages[transition.fromPage] : visiblePage;
  const incomingPage = transition ? pages[transition.toPage] : null;
  const activePage = transition && !transition.interactive ? transition.toPage : page;
  const pagerCenter = Math.min(Math.max(activePage, 2), Math.max(0, pages.length - 3));
  const numberedPages = advanceByOne ? visiblePages(pagerCenter, pages.length, 2) : [];
  const hasEdges = advanceByOne && pages.length > 1;
  const edgePage = transition?.fromPage ?? page;
  const previousCover = hasEdges ? recommendations[normalizePage(edgePage - 1)]?.coverImage : null;
  const nextCover = hasEdges ? recommendations[normalizePage(edgePage + itemsPerPage)]?.coverImage : null;
  const replacementPreviousCover = hasEdges && transition ? recommendations[normalizePage(transition.toPage - 1)]?.coverImage : null;
  const replacementNextCover = hasEdges && transition ? recommendations[normalizePage(transition.toPage + itemsPerPage)]?.coverImage : null;

  return (
    <div
      className={`home-recommendation-carousel${respectReducedMotion ? "" : " carousel-motion-enabled"}`}
      ref={rootRef}
      onPointerEnter={event => { if (event.pointerType === "mouse") setHovered(true); }}
      onPointerLeave={event => { if (event.pointerType === "mouse") setHovered(false); }}
      onFocusCapture={event => setFocused(event.target.matches(":focus-visible") || Boolean(event.target.closest("dialog[open]")))}
      onBlurCapture={event => { if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false); }}
    >
      <div className={`home-carousel-stage${hasEdges ? " has-edges" : ""}${transition ? " is-moving" : ""}`}>
        {hasEdges && <button type="button" className="home-carousel-edge home-carousel-edge-left" onClick={() => stepPage(-1)} aria-label={t("home.previousRecommendationPreview")} title={t("home.previousRecommendationPreview")}>
          <EdgeCover variant="current" cover={previousCover} loaded={loadedEdgeCovers.has(previousCover)} onStatus={updateEdgeCover} />
          <EdgeCover variant="replacement" cover={replacementPreviousCover} loaded={loadedEdgeCovers.has(replacementPreviousCover)} onStatus={updateEdgeCover} />
          <span className="home-carousel-edge-arrow" aria-hidden="true"><ChevronLeft size={25} /></span>
        </button>}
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
          <div className="home-carousel-slide" data-carousel-layer="outgoing" aria-hidden={Boolean(transition && !transition.interactive)} inert={Boolean(transition && !transition.interactive)}>
            <RecommendationList recommendations={outgoingPage} onSelect={onSelect} onDismiss={onDismiss} />
          </div>
          {incomingPage && (
            <div className="home-carousel-slide home-carousel-slide-incoming" data-carousel-layer="incoming" aria-hidden={Boolean(transition?.interactive)} inert={Boolean(transition?.interactive)}>
              <RecommendationList recommendations={incomingPage} onSelect={onSelect} onDismiss={onDismiss} />
            </div>
          )}
        </div>

        {hasEdges && <button type="button" className="home-carousel-edge home-carousel-edge-right" onClick={() => stepPage(1)} aria-label={t("home.nextRecommendationPreview")} title={t("home.nextRecommendationPreview")}>
          <EdgeCover variant="current" cover={nextCover} loaded={loadedEdgeCovers.has(nextCover)} onStatus={updateEdgeCover} />
          <EdgeCover variant="replacement" cover={replacementNextCover} loaded={loadedEdgeCovers.has(replacementNextCover)} onStatus={updateEdgeCover} />
          <span className="home-carousel-edge-arrow" aria-hidden="true"><ChevronRight size={25} /></span>
        </button>}
      </div>

      {pages.length > 1 && (
        <div className="home-carousel-controls" role="group" aria-label={t("home.recommendationCarousel")}>
          {autoPlay && !reducedMotion && <button type="button" className="home-carousel-playback" onClick={() => setPaused(value => !value)} aria-label={t(paused ? "home.resumeRecommendations" : "home.pauseRecommendations")}>
            {paused ? <Play size={16} /> : <Pause size={16} />}
          </button>}
          {advanceByOne && <button type="button" onClick={() => selectPosition(0)} disabled={page === 0 && !transition} aria-label={t("home.firstRecommendation")} title={t("home.firstRecommendation")}>
            <ChevronsLeft size={18} />
          </button>}
          <button type="button" onClick={() => stepPage(-1)} aria-label={t("home.previousRecommendations")}>
            <ChevronLeft size={18} />
          </button>
          {advanceByOne ? (
            <div className="home-carousel-page-buttons" role="group" aria-label={t("home.selectRecommendationPosition")}>
              {numberedPages.map((item, index) => {
                if (item === "ellipsis") {
                  const before = numberedPages[index - 1];
                  const after = numberedPages[index + 1];
                  const target = after <= activePage ? Math.max(before + 1, after - 5) : Math.min(after - 1, before + 5);
                  return <button type="button" className="home-carousel-ellipsis" key={`ellipsis-${index}`} onClick={() => selectPosition(target)} aria-label={t("home.goToRecommendationPosition", { position: target + 1 })}>…</button>;
                }
                const distant = Math.abs(item - activePage) > 1 && item !== 0 && item !== pages.length - 1;
                return (
                  <button type="button" className={`${item === activePage ? "active" : ""}${distant ? " is-distant" : ""}`} key={item} onClick={() => selectPosition(item)} aria-current={item === activePage ? "page" : undefined} aria-label={t("home.goToRecommendationPosition", { position: item + 1 })}>
                    {item + 1}
                  </button>
                );
              })}
            </div>
          ) : pages.length <= 5 ? <div className="home-carousel-dots">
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
          </div> : <span className="home-carousel-page" aria-live={rotating ? "off" : "polite"}>{t("home.recommendationPage", { current: page + 1, total: pages.length })}</span>}
          <button type="button" onClick={() => stepPage(1)} aria-label={t("home.nextRecommendations")}>
            <ChevronRight size={18} />
          </button>
          {advanceByOne && <button type="button" onClick={() => selectPosition(pages.length - 1)} disabled={page === pages.length - 1 && !transition} aria-label={t("home.lastRecommendation")} title={t("home.lastRecommendation")}>
            <ChevronsRight size={18} />
          </button>}

        </div>
      )}
    </div>
  );
}

function EdgeCover({ variant, cover, loaded, onStatus }) {
  return (
    <span className={`skeleton-bone home-carousel-edge-${variant}${loaded ? " is-cover-loaded" : ""}`}>
      {cover && (
        <img
          key={cover}
          className="home-carousel-edge-cover"
          src={cover}
          alt=""
          loading="lazy"
          decoding="async"
          draggable={false}
          onLoad={() => onStatus(cover, true)}
          onError={() => onStatus(cover, false)}
        />
      )}
    </span>
  );
}

function useReducedMotion() {
  const [reducedMotion, setReducedMotion] = useState(() => window.matchMedia("(prefers-reduced-motion: reduce)").matches);

  useEffect(() => {
    const query = window.matchMedia("(prefers-reduced-motion: reduce)");
    const updatePreference = (event) => setReducedMotion(event.matches);
    if (query.addEventListener) {
      query.addEventListener("change", updatePreference);
      return () => query.removeEventListener("change", updatePreference);
    }
    query.addListener(updatePreference);
    return () => query.removeListener(updatePreference);
  }, []);

  return reducedMotion;
}
