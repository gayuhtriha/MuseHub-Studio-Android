#![deny(clippy::unwrap_used, clippy::expect_used)]

pub mod sqlite_worker;

uniffi::setup_scaffolding!();

use base64::{engine::general_purpose::STANDARD as BASE64, Engine as _};
use musehub_shared::{ContainerId, DomSelectorConfig, TaskPriority};
use rand::Rng;
use regex::Regex;
use sha2::{Digest, Sha256};
use std::collections::{HashMap, HashSet, VecDeque};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{LazyLock, Mutex};
use std::time::{SystemTime, UNIX_EPOCH};

static FENCED_CODE_RE: LazyLock<Option<Regex>> =
    LazyLock::new(|| Regex::new(r"(?s)```.*?```").ok());
static INLINE_CODE_RE: LazyLock<Option<Regex>> =
    LazyLock::new(|| Regex::new(r"`[^`\n]+`").ok());
static DELEGATION_RE: LazyLock<Option<Regex>> = LazyLock::new(|| {
    Regex::new(
        r"(?s)\[MH_DEL\s*:\s*(CTR-0[1-5])\s*:\s*([A-Z0-9]{4})\s*:\s*([A-Za-z0-9_-]+)\](.*?)\[/MH_DEL\]",
    )
    .ok()
});
static SECRET_RE: LazyLock<Option<Regex>> = LazyLock::new(|| {
    Regex::new(r"(?i)(Bearer\s+[A-Za-z0-9\._\-]+|sk-[A-Za-z0-9]{16,}|ghp_[A-Za-z0-9]{20,}|cookie=[^\s;]+)")
        .ok()
});
static HTML_TAG_RE: LazyLock<Option<Regex>> =
    LazyLock::new(|| Regex::new(r"<[^>]+>").ok());

#[derive(Debug, Clone, uniffi::Record)]
pub struct QueuedDispatch {
    pub task_id: String,
    pub epoch: u64,
    pub batch_id: String,
    pub target: ContainerId,
    pub priority: TaskPriority,
    pub payload_base64: String,
    pub jitter_ms: u64,
    pub tried_mask: u8,
    pub deadline_unix_sec: u64,
}

#[derive(Debug, Clone, uniffi::Enum)]
pub enum SwarmAction {
    InjectBase64Prompt(QueuedDispatch),
    PressStopButton { target: ContainerId },
    RequestProofRetry { target: ContainerId, prompt_base64: String },
    WakeOrchestrator { batch_id: String, report_markdown: String },
    EscalateAllWorkersExhausted { batch_id: String, reason: String },
    NoOp,
}

struct SwarmBatchState {
    #[allow(dead_code)]
    batch_id: String,
    goal_anchor: String,
    active_branches: usize,
    total_hops: u8,
    blackboard_lines: VecDeque<String>,
    collected_reports: Vec<String>,
}

struct EngineInner {
    batches: HashMap<String, SwarmBatchState>,
    active_nonces: HashMap<ContainerId, String>,
    fg_queues: HashMap<ContainerId, VecDeque<QueuedDispatch>>,
    bg_queues: HashMap<ContainerId, VecDeque<QueuedDispatch>>,
    in_flight: HashMap<ContainerId, QueuedDispatch>,
    last_output_hashes: HashMap<ContainerId, (String, u8)>,
    selector_config: DomSelectorConfig,
    max_concurrent_workers: usize,
}

#[derive(uniffi::Object)]
pub struct SwarmEngine {
    epoch: AtomicU64,
    inner: Mutex<EngineInner>,
}

impl Default for SwarmEngine {
    fn default() -> Self {
        Self::new()
    }
}

#[uniffi::export]
impl SwarmEngine {
    #[uniffi::constructor]
    pub fn new() -> Self {
        Self {
            epoch: AtomicU64::new(1),
            inner: Mutex::new(EngineInner {
                batches: HashMap::new(),
                active_nonces: HashMap::new(),
                fg_queues: HashMap::new(),
                bg_queues: HashMap::new(),
                in_flight: HashMap::new(),
                last_output_hashes: HashMap::new(),
                selector_config: DomSelectorConfig::default(),
                max_concurrent_workers: 4,
            }),
        }
    }



    pub fn current_epoch(&self) -> u64 {
        self.epoch.load(Ordering::SeqCst)
    }

    pub fn start_batch(&self, batch_id: &str, goal_anchor: &str) -> String {
        let mut rng = rand::thread_rng();
        let nonce = format!("{:04X}", rng.gen::<u16>());
        let mut state = self.lock_inner();
        state.active_nonces.insert(ContainerId::Ctr01, nonce.clone());
        state.batches.insert(
            batch_id.to_string(),
            SwarmBatchState {
                batch_id: batch_id.to_string(),
                goal_anchor: goal_anchor.to_string(),
                active_branches: 0,
                total_hops: 0,
                blackboard_lines: VecDeque::new(),
                collected_reports: Vec::new(),
            },
        );
        nonce
    }


    pub fn emergency_stop(&self) -> Vec<SwarmAction> {
        let _new_epoch = self.epoch.fetch_add(1, Ordering::SeqCst) + 1;
        let mut actions = Vec::new();
        {
            let mut state = self.lock_inner();
            for ctr in state.in_flight.keys() {
                actions.push(SwarmAction::PressStopButton { target: *ctr });
            }
            state.batches.clear();
            state.fg_queues.clear();
            state.bg_queues.clear();
            state.in_flight.clear();
        }
        actions
    }

    pub fn on_memory_pressure(&self, is_low_memory: bool) {
        let mut state = self.lock_inner();
        state.max_concurrent_workers = if is_low_memory { 2 } else { 4 };
    }

    pub fn update_selector_config(&self, config: DomSelectorConfig) {
        let mut state = self.lock_inner();
        state.selector_config = config;
    }

    pub fn get_selector_config(&self) -> DomSelectorConfig {
        let state = self.lock_inner();
        state.selector_config.clone()
    }





    pub fn pop_next_for_container(&self, target: ContainerId) -> Option<SwarmAction> {
        let current_epoch = self.epoch.load(Ordering::SeqCst);
        let mut state = self.lock_inner();

        if state.in_flight.contains_key(&target) {
            return None;
        }
        if target != ContainerId::Ctr01 && state.in_flight.len() >= state.max_concurrent_workers {
            return None;
        }

        let next_item = state
            .fg_queues
            .get_mut(&target)
            .and_then(|q| q.pop_front())
            .or_else(|| state.bg_queues.get_mut(&target).and_then(|q| q.pop_front()));

        if let Some(mut item) = next_item {
            if item.epoch != current_epoch {
                return None;
            }
            item.deadline_unix_sec = Self::now_unix_sec() + 360;
            state.in_flight.insert(target, item.clone());
            return Some(SwarmAction::InjectBase64Prompt(item));
        }
        None
    }

    pub fn handle_worker_failure(
        &self,
        failed: ContainerId,
        batch_id: &str,
        reason: &str,
    ) -> SwarmAction {
        let current_epoch = self.epoch.load(Ordering::SeqCst);
        let mut state = self.lock_inner();

        let previous = state.in_flight.remove(&failed);
        let mut tried_mask = previous.as_ref().map(|p| p.tried_mask).unwrap_or(0) | failed.bit_mask();

        const CANDIDATES: [ContainerId; 3] = [
            ContainerId::Ctr02,
            ContainerId::Ctr05,
            ContainerId::Ctr03,
        ];

        if let Some(&fallback) = CANDIDATES
            .iter()
            .find(|c| (tried_mask & c.bit_mask()) == 0)
        {
            tried_mask |= fallback.bit_mask();
            let jitter = rand::thread_rng().gen_range(350..=1200);
            let retry_item = QueuedDispatch {
                task_id: format!("failover-{}", Self::now_unix_sec()),
                epoch: current_epoch,
                batch_id: batch_id.to_string(),
                target: fallback,
                priority: TaskPriority::ForegroundInteractive,
                payload_base64: previous
                    .map(|p| p.payload_base64)
                    .unwrap_or_else(|| BASE64.encode(reason.as_bytes())),
                jitter_ms: jitter,
                tried_mask,
                deadline_unix_sec: Self::now_unix_sec() + 360,
            };
            Self::enqueue_locked(&mut state, retry_item);
            return SwarmAction::NoOp;
        }

        if let Some(batch) = state.batches.get_mut(batch_id) {
            batch.active_branches = batch.active_branches.saturating_sub(1);
        }
        SwarmAction::EscalateAllWorkersExhausted {
            batch_id: batch_id.to_string(),
            reason: format!("Seluruh kandidat pekerja gagal: {reason}"),
        }
    }

    pub fn process_turn_output(
        &self,
        task_epoch: u64,
        source: ContainerId,
        batch_id: &str,
        raw_markdown: &str,
    ) -> Vec<SwarmAction> {
        if task_epoch != self.epoch.load(Ordering::SeqCst) {
            return vec![SwarmAction::NoOp];
        }

        let mut actions = Vec::new();
        let mut state = self.lock_inner();
        let previous_task = state.in_flight.remove(&source);
        let current_mask = previous_task.map(|t| t.tried_mask).unwrap_or(source.bit_mask());

        if source != ContainerId::Ctr01 {
            let mut hasher = Sha256::new();
            hasher.update(raw_markdown.trim().as_bytes());
            let digest = format!("{:x}", hasher.finalize());

            let entry = state
                .last_output_hashes
                .entry(source)
                .or_insert((String::new(), 0));
            if entry.0 == digest {
                entry.1 = entry.1.saturating_add(1);
            } else {
                *entry = (digest, 1);
            }
            if entry.1 >= 2 {
                drop(state);
                return vec![self.handle_worker_failure(
                    source,
                    batch_id,
                    "Semantic StuckDetector: output identik berulang 2x",
                )];
            }
        }

        let stripped = Self::strip_code_blocks(raw_markdown);
        let expected_nonce = state.active_nonces.get(&source).cloned().unwrap_or_default();
        let mut deleg_targets = Vec::new();
        let mut seen = HashSet::new();

        if let Some(re) = DELEGATION_RE.as_ref() {
            for cap in re.captures_iter(&stripped) {
                let Some(target) = ContainerId::from_code(&cap[1]) else { continue };
                let nonce = &cap[2];
                let cap_batch = &cap[3];
                let body = cap[4].trim();

                if nonce == expected_nonce
                    && cap_batch == batch_id
                    && target != source
                    && seen.insert(target)
                {
                    deleg_targets.push((target, body.to_string()));
                }
            }
        }

        if !deleg_targets.is_empty() {
            let goal_anchor = state
                .batches
                .get(batch_id)
                .map(|b| b.goal_anchor.clone())
                .unwrap_or_default();
            let blackboard = state
                .batches
                .get(batch_id)
                .map(|b| b.blackboard_lines.iter().cloned().collect::<Vec<_>>().join("\n"))
                .unwrap_or_default();

            if let Some(batch) = state.batches.get_mut(batch_id) {
                if batch.total_hops >= 6 {
                    let report = batch.collected_reports.join("\n\n---\n\n");
                    state.batches.remove(batch_id);
                    return vec![SwarmAction::WakeOrchestrator {
                        batch_id: batch_id.to_string(),
                        report_markdown: format!("Batas maxTotalHops (6) tercapai.\n\n{report}"),
                    }];
                }
                batch.total_hops += 1;
                if source != ContainerId::Ctr01 {
                    batch.active_branches = batch
                        .active_branches
                        .saturating_sub(1)
                        .saturating_add(deleg_targets.len());
                } else {
                    batch.active_branches = batch.active_branches.saturating_add(deleg_targets.len());
                }
            }

            let mut rng = rand::thread_rng();
            for (target, body) in deleg_targets {
                let new_nonce = format!("{:04X}", rng.gen::<u16>());
                state.active_nonces.insert(target, new_nonce.clone());
                let envelope = format!(
                    "[ORIGINAL_GOAL_ANCHOR]\n{goal_anchor}\n\n[BLACKBOARD_STATE]\n{blackboard}\n\n[TASK_NONCE:{new_nonce}]\n{body}"
                );
                let item = QueuedDispatch {
                    task_id: format!("hop-{}-{}", target.as_code(), Self::now_unix_sec()),
                    epoch: task_epoch,
                    batch_id: batch_id.to_string(),
                    target,
                    priority: TaskPriority::BackgroundBatch,
                    payload_base64: BASE64.encode(envelope.as_bytes()),
                    jitter_ms: rng.gen_range(350..=1200),
                    tried_mask: current_mask | target.bit_mask(),
                    deadline_unix_sec: Self::now_unix_sec() + 360,
                };
                Self::enqueue_locked(&mut state, item);
            }
            return actions;
        }

        if source != ContainerId::Ctr01 {
            if !Self::has_concrete_proof(raw_markdown) {
                let retry_msg =
                    "BUKTI KOSONG: Eksekusi perintah di VM/Spaces terlebih dahulu dan sertakan path file, output command, atau URL preview.";
                return vec![SwarmAction::RequestProofRetry {
                    target: source,
                    prompt_base64: BASE64.encode(retry_msg.as_bytes()),
                }];
            }

            let sanitized = Self::redact_secrets(raw_markdown);
            let boomerang_summary: String = sanitized.chars().take(1500).collect();

            if let Some(batch) = state.batches.get_mut(batch_id) {
                if batch.blackboard_lines.len() >= 5 {
                    batch.blackboard_lines.pop_front();
                }
                batch
                    .blackboard_lines
                    .push_back(format!("• {} selesai dengan bukti terverifikasi.", source.as_code()));
                batch
                    .collected_reports
                    .push(format!("### Laporan {}\n{}", source.as_code(), boomerang_summary));
                batch.active_branches = batch.active_branches.saturating_sub(1);

                if batch.active_branches == 0 {
                    let aggregated = batch.collected_reports.join("\n\n---\n\n");
                    state.batches.remove(batch_id);
                    actions.push(SwarmAction::WakeOrchestrator {
                        batch_id: batch_id.to_string(),
                        report_markdown: aggregated,
                    });
                }
            }
        }

        actions
    }
}

impl SwarmEngine {
    fn lock_inner(&self) -> std::sync::MutexGuard<'_, EngineInner> {
        match self.inner.lock() {
            Ok(guard) => guard,
            Err(poisoned) => poisoned.into_inner(),
        }
    }

    fn now_unix_sec() -> u64 {
        SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_secs())
            .unwrap_or(0)
    }

    fn strip_code_blocks(raw: &str) -> String {
        let no_fenced = match FENCED_CODE_RE.as_ref() {
            Some(re) => re.replace_all(raw, ""),
            None => std::borrow::Cow::Borrowed(raw),
        };
        match INLINE_CODE_RE.as_ref() {
            Some(re) => re.replace_all(&no_fenced, "").to_string(),
            None => no_fenced.to_string(),
        }
    }

    fn enqueue_locked(state: &mut EngineInner, item: QueuedDispatch) {
        let queue_map = match item.priority {
            TaskPriority::ForegroundInteractive => &mut state.fg_queues,
            _ => &mut state.bg_queues,
        };
        queue_map.entry(item.target).or_default().push_back(item);
    }

    pub fn html_fragment_to_markdown(html: &str) -> String {
        let normalized = html
            .replace("</td>", " | ")
            .replace("</th>", " | ")
            .replace("</tr>", "\n")
            .replace("</table>", "\n\n")
            .replace("<br>", "\n")
            .replace("<br/>", "\n")
            .replace("<br />", "\n")
            .replace("</p>", "\n\n")
            .replace("</h1>", "\n\n")
            .replace("</h2>", "\n\n")
            .replace("</h3>", "\n\n")
            .replace("</h4>", "\n\n")
            .replace("</blockquote>", "\n\n")
            .replace("</div>", "\n")
            .replace("</li>", "\n")
            .replace("<li>", "- ")
            .replace("<pre><code>", "\n```\n")
            .replace("</code></pre>", "\n```\n")
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&");
        let stripped = match HTML_TAG_RE.as_ref() {
            Some(re) => re.replace_all(&normalized, "").to_string(),
            None => normalized,
        };
        stripped
            .lines()
            .map(|l| l.trim_end())
            .collect::<Vec<_>>()
            .join("\n")
            .trim()
            .to_string()
    }

    pub fn redact_secrets(text: &str) -> String {
        match SECRET_RE.as_ref() {
            Some(re) => re.replace_all(text, "[REDACTED_SECRET]").to_string(),
            None => text.to_string(),
        }
    }

    pub fn has_concrete_proof(output: &str) -> bool {
        const PROOFS: [&str; 8] = [
            "~/workspace/",
            "https://preview.muse.ai/",
            "http://",
            "https://",
            "PASS",
            "FAIL",
            "exit code",
            "```",
        ];
        PROOFS.iter().any(|p| output.contains(p))
    }
}

#[uniffi::export]
pub fn html_fragment_to_markdown(html: String) -> String {
    SwarmEngine::html_fragment_to_markdown(&html)
}

#[uniffi::export]
pub fn redact_secrets(text: String) -> String {
    SwarmEngine::redact_secrets(&text)
}

#[uniffi::export]
pub fn has_concrete_proof(output: String) -> bool {
    SwarmEngine::has_concrete_proof(&output)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_fenced_code_block_does_not_trigger_false_handoff() {
        let engine = SwarmEngine::new();
        let nonce = engine.start_batch("B01", "Uji parser");
        let fake_example = format!(
            "Contoh:\n```\n[MH_DEL:CTR-02:{nonce}:B01]Jangan dieksekusi[/MH_DEL]\n```"
        );
        let actions = engine.process_turn_output(1, ContainerId::Ctr01, "B01", &fake_example);
        assert!(actions.is_empty());
    }

    #[test]
    fn test_secret_redaction_strips_tokens() {
        let raw = "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.x.y & sk-1234567890abcdef1234";
        let clean = SwarmEngine::redact_secrets(raw);
        assert!(!clean.contains("eyJhbGciOi"));
        assert!(!clean.contains("sk-1234567890"));
        assert!(clean.contains("[REDACTED_SECRET]"));
    }

    #[test]
    fn test_5bit_failover_exhausts_deterministically() {
        let engine = SwarmEngine::new();
        let _ = engine.start_batch("B02", "Test failover");

        assert!(matches!(
            engine.handle_worker_failure(ContainerId::Ctr02, "B02", "Quota"),
            SwarmAction::NoOp
        ));
        assert!(engine.pop_next_for_container(ContainerId::Ctr05).is_some());

        assert!(matches!(
            engine.handle_worker_failure(ContainerId::Ctr05, "B02", "Auth"),
            SwarmAction::NoOp
        ));
        assert!(engine.pop_next_for_container(ContainerId::Ctr03).is_some());

        assert!(matches!(
            engine.handle_worker_failure(ContainerId::Ctr03, "B02", "Timeout"),
            SwarmAction::EscalateAllWorkersExhausted { .. }
        ));
    }


    #[test]
    fn test_html_table_and_paragraphs_preserve_separators() {
        let html = "<p>Ringkasan</p><table><tr><th>Seat</th><th>Status</th></tr><tr><td>CTR-01</td><td>OK</td></tr></table>";
        let md = SwarmEngine::html_fragment_to_markdown(html);
        assert!(md.contains("Ringkasan"));
        assert!(md.contains("Seat | Status"));
        assert!(md.contains("CTR-01 | OK"));
    }

    #[test]
    fn test_emergency_stop_advances_epoch() {
        let engine = SwarmEngine::new();
        let before = engine.current_epoch();
        let _ = engine.emergency_stop();
        assert_eq!(engine.current_epoch(), before + 1);
    }
}
