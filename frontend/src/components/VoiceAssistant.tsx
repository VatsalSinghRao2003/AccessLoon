import React, { useEffect, useRef, useState } from 'react';
import { Mic, MicOff, Send, Volume2, VolumeX, X, Sparkles } from 'lucide-react';
import { api } from '../api';
import { AssistantResponse, Role } from '../types';

interface Props {
  userRole: Role;
  onNavigate: (tab: string) => void;
  onAction: (action: string) => void;
  onFlash: (msg: string, isErr?: boolean) => void;
}

interface SpeechRecognitionLike {
  lang: string;
  interimResults: boolean;
  maxAlternatives: number;
  start: () => void;
  stop: () => void;
  onresult: ((e: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
  onerror: ((e: { error: string }) => void) | null;
  onend: (() => void) | null;
}

type SpeechCtor = new () => SpeechRecognitionLike;

interface ChatEntry {
  from: 'user' | 'assistant';
  text: string;
  intent?: string;
}

const ROLE_PROMPTS: Record<Role, string[]> = {
  EMPLOYEE: ['Show my priorities', 'Summarize pending requests', 'Raise incident'],
  MANAGER: ['Show my priorities', 'Open approvals', 'Show open incidents'],
  SECURITY_REVIEWER: ['Show my priorities', 'Show open incidents', 'Analyze suspicious login attempt'],
  POLICY_ADMIN: ['Show my priorities', 'Open catalog', 'Search policy for least privilege'],
  AUDITOR: ['Show my priorities', 'Open audit log', 'Show open incidents'],
  PLATFORM_OWNER: ['Show my priorities', 'Open approvals', 'Open audit log'],
};

export const VoiceAssistant: React.FC<Props> = ({ userRole, onNavigate, onAction, onFlash }) => {
  const [open, setOpen] = useState(false);
  const [listening, setListening] = useState(false);
  const [ttsEnabled, setTtsEnabled] = useState(true);
  const [input, setInput] = useState('');
  const [busy, setBusy] = useState(false);
  const [messages, setMessages] = useState<ChatEntry[]>([
    {
      from: 'assistant',
      text: 'Hi! Tap the mic or type a command — e.g. "show my priorities", "raise incident", or "summarize pending requests". Read-only advisory assistant.',
    },
  ]);

  const recognitionRef = useRef<SpeechRecognitionLike | null>(null);
  const speechSupported =
    typeof window !== 'undefined' &&
    Boolean(
      (window as unknown as { SpeechRecognition?: SpeechCtor; webkitSpeechRecognition?: SpeechCtor }).SpeechRecognition ||
        (window as unknown as { SpeechRecognition?: SpeechCtor; webkitSpeechRecognition?: SpeechCtor }).webkitSpeechRecognition
    );

  useEffect(() => {
    return () => {
      try {
        recognitionRef.current?.stop();
        window.speechSynthesis?.cancel();
      } catch {
        // ignore cleanup errors
      }
    };
  }, []);

  function speak(text: string) {
    if (!ttsEnabled || typeof window === 'undefined' || !('speechSynthesis' in window)) return;
    try {
      window.speechSynthesis.cancel();
      const utter = new SpeechSynthesisUtterance(text);
      utter.rate = 1.02;
      window.speechSynthesis.speak(utter);
    } catch {
      // ignore TTS errors
    }
  }

  async function runCommand(rawText: string) {
    const text = rawText.trim();
    if (!text) return;
    setMessages((prev) => [...prev, { from: 'user', text }]);
    setInput('');
    setBusy(true);
    try {
      const res = await api<AssistantResponse>('/assistant/query', {
        method: 'POST',
        body: JSON.stringify({ query: text }),
      });
      setMessages((prev) => [...prev, { from: 'assistant', text: res.reply, intent: res.intent }]);
      speak(res.reply);
      if (res.suggestedTab) onNavigate(res.suggestedTab);
      if (res.suggestedAction) onAction(res.suggestedAction);
      if (res.injectionDetected) {
        onFlash('Voice command contained an unsafe instruction and was neutralized.', true);
      }
    } catch (e: unknown) {
      const msg = (e as Error).message || 'Assistant unavailable.';
      setMessages((prev) => [...prev, { from: 'assistant', text: msg }]);
    } finally {
      setBusy(false);
    }
  }

  function toggleListening() {
    if (!speechSupported) {
      onFlash('Speech recognition is unavailable in this browser. Type your command below.', true);
      return;
    }
    if (listening) {
      recognitionRef.current?.stop();
      setListening(false);
      return;
    }
    const Ctor =
      (window as unknown as { SpeechRecognition?: SpeechCtor; webkitSpeechRecognition?: SpeechCtor }).SpeechRecognition ||
      (window as unknown as { SpeechRecognition?: SpeechCtor; webkitSpeechRecognition?: SpeechCtor }).webkitSpeechRecognition;
    if (!Ctor) return;

    const rec = new Ctor();
    rec.lang = 'en-US';
    rec.interimResults = false;
    rec.maxAlternatives = 1;
    rec.onresult = (event) => {
      const transcript = event.results?.[0]?.[0]?.transcript || '';
      if (transcript) {
        setInput(transcript);
        runCommand(transcript);
      }
    };
    rec.onerror = (event) => {
      setListening(false);
      if (event.error !== 'no-speech' && event.error !== 'aborted') {
        onFlash(`Microphone error: ${event.error}`, true);
      }
    };
    rec.onend = () => setListening(false);
    recognitionRef.current = rec;
    setOpen(true);
    setListening(true);
    try {
      rec.start();
    } catch {
      setListening(false);
    }
  }

  return (
    <>
      {open && (
        <div className="voice-drawer" role="dialog" aria-label="Voice & AI Assistant">
          <div className="voice-drawer-header">
            <div className="row" style={{ gap: 6 }}>
              <Sparkles size={15} color="var(--accent)" />
              <strong style={{ fontSize: 13 }}>Voice &amp; AI Assistant</strong>
            </div>
            <div className="row" style={{ gap: 4 }}>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => setTtsEnabled((v) => !v)}
                title={ttsEnabled ? 'Mute voice replies' : 'Speak replies aloud'}
              >
                {ttsEnabled ? <Volume2 size={14} /> : <VolumeX size={14} />}
              </button>
              <button type="button" className="btn btn-ghost btn-sm" onClick={() => setOpen(false)} aria-label="Close">
                <X size={14} />
              </button>
            </div>
          </div>

          <div className="voice-messages">
            {messages.map((m, i) => (
              <div key={i} className={`voice-msg ${m.from}`}>
                <div>{m.text}</div>
                {m.intent && <span className="voice-intent">{m.intent}</span>}
              </div>
            ))}
          </div>

          <div className="voice-chips">
            {ROLE_PROMPTS[userRole].map((p) => (
              <button key={p} type="button" className="voice-chip" onClick={() => runCommand(p)} disabled={busy}>
                {p}
              </button>
            ))}
          </div>

          <form
            className="voice-input-row"
            onSubmit={(e) => {
              e.preventDefault();
              runCommand(input);
            }}
          >
            <button
              type="button"
              className={`btn btn-sm ${listening ? 'btn-reject voice-pulse' : 'btn-secondary'}`}
              onClick={toggleListening}
              title={listening ? 'Stop listening' : 'Start voice command'}
            >
              {listening ? <MicOff size={14} /> : <Mic size={14} />}
            </button>
            <input
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder={listening ? 'Listening…' : 'Speak or type a command…'}
              disabled={busy}
            />
            <button type="submit" className="btn btn-primary btn-sm" disabled={busy || !input.trim()}>
              <Send size={13} />
            </button>
          </form>
        </div>
      )}

      <button
        type="button"
        className={`voice-fab ${listening ? 'voice-pulse' : ''}`}
        onClick={() => (open ? toggleListening() : setOpen(true))}
        aria-label="Open Voice & AI Assistant"
        title="Voice & AI Assistant"
      >
        {listening ? <MicOff size={20} /> : <Mic size={20} />}
      </button>
    </>
  );
};
