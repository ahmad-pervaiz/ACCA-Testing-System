"use client";
import { useState } from "react";
export function QuestionComposer({
  onAdd,
}: {
  onAdd: (question: Record<string, unknown>) => void;
}) {
  const [chapter,setChapter]=useState("");const [topic,setTopic]=useState("");
  const [prompt, setPrompt] = useState("");
  const [kind, setKind] = useState("SINGLE_CHOICE");
  const [options, setOptions] = useState(["", "", "", ""]);
  const [answer, setAnswer] = useState("");
  const [marks, setMarks] = useState(2);
  const [explanation, setExplanation] = useState("");
  const [error, setError] = useState("");
  function add() {
    if (!prompt.trim() || !answer.trim()) {
      setError("Enter the question and its answer.");
      return;
    }
    setError("");
    onAdd({
      question_text: prompt, chapter, topic,
      type: kind,
      options: kind.endsWith("CHOICE")
        ? Object.fromEntries(
            options.map((text, i) => [String.fromCharCode(65 + i), text]),
          )
        : {},
      answer:
        kind === "MULTIPLE_CHOICE"
          ? answer.split(",").map((v) => v.trim())
          : kind === "NUMERIC"
            ? Number(answer)
            : answer,
      marks,
      explanation,
    });
  }
  return (
    <details className="rounded-lg border border-border bg-background p-5">
      <summary className="cursor-pointer font-semibold">
        Write a question manually
      </summary>
      <div className="mt-4 space-y-4">
        <div className="grid gap-3 md:grid-cols-2"><label className="text-sm font-medium">Chapter<input className="el-input" maxLength={160} value={chapter} onChange={e=>setChapter(e.target.value)}/></label><label className="text-sm font-medium">Topic<input className="el-input" maxLength={160} value={topic} onChange={e=>setTopic(e.target.value)}/></label></div>
<label className="block text-sm font-medium">
          Question
          <textarea
            className="el-input"
            rows={3}
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
          />
        </label>
        <div className="grid gap-4 md:grid-cols-2">
          <label className="text-sm font-medium">
            Question type
            <select
              className="el-input"
              value={kind}
              onChange={(e) => setKind(e.target.value)}
            >
              {[
                "SINGLE_CHOICE",
                "MULTIPLE_CHOICE",
                "NUMERIC",
                "SHORT_TEXT",
              ].map((type) => (
                <option key={type}>{type}</option>
              ))}
            </select>
          </label>
          <label className="text-sm font-medium">
            Marks
            <input
              className="el-input"
              type="number"
              min={0.01}
              step={0.01}
              value={marks}
              onChange={(e) => setMarks(Number(e.target.value))}
            />
          </label>
        </div>
        {kind.endsWith("CHOICE") && (
          <div className="grid gap-3 md:grid-cols-2">
            {options.map((value, i) => (
              <label key={i} className="text-sm font-medium">
                Option {String.fromCharCode(65 + i)}
                <input
                  className="el-input"
                  value={value}
                  onChange={(e) =>
                    setOptions((previous) =>
                      previous.map((item, j) =>
                        j === i ? e.target.value : item,
                      ),
                    )
                  }
                />
              </label>
            ))}
          </div>
        )}
        <label className="block text-sm font-medium">
          Correct answer
          {kind === "MULTIPLE_CHOICE"
            ? " (comma-separated option letters)"
            : kind === "SINGLE_CHOICE"
              ? " (option letter)"
              : ""}
          <input
            className="el-input"
            value={answer}
            onChange={(e) => setAnswer(e.target.value)}
          />
        </label>
        <label className="block text-sm font-medium">
          Explanation
          <textarea
            className="el-input"
            value={explanation}
            onChange={(e) => setExplanation(e.target.value)}
          />
        </label>
        {error && (
          <p role="alert" className="text-danger">
            {error}
          </p>
        )}
        <button type="button" className="el-button" onClick={add}>
          Add to examination JSON
        </button>
        <p className="text-sm text-muted-foreground">
          Validate the complete examination before creating a draft.
        </p>
      </div>
    </details>
  );
}
