use serde::{Deserialize, Serialize};
use std::collections::HashMap;

uniffi::setup_scaffolding!();

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize, uniffi::Enum)]
pub enum ContainerId {
    Ctr01,
    Ctr02,
    Ctr03,
    Ctr04,
    Ctr05,
    #[serde(other)]
    Unknown,
}

impl ContainerId {
    pub fn as_code(&self) -> &'static str {
        match self {
            Self::Ctr01 => "CTR-01",
            Self::Ctr02 => "CTR-02",
            Self::Ctr03 => "CTR-03",
            Self::Ctr04 => "CTR-04",
            Self::Ctr05 => "CTR-05",
            Self::Unknown => "CTR-00",
        }
    }

    pub fn from_code(code: &str) -> Option<Self> {
        match code.trim() {
            "CTR-01" => Some(Self::Ctr01),
            "CTR-02" => Some(Self::Ctr02),
            "CTR-03" => Some(Self::Ctr03),
            "CTR-04" => Some(Self::Ctr04),
            "CTR-05" => Some(Self::Ctr05),
            _ => None,
        }
    }

    pub fn bit_mask(&self) -> u8 {
        match self {
            Self::Ctr01 => 1 << 0,
            Self::Ctr02 => 1 << 1,
            Self::Ctr03 => 1 << 2,
            Self::Ctr04 => 1 << 3,
            Self::Ctr05 => 1 << 4,
            Self::Unknown => 0,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize, uniffi::Enum)]
pub enum TaskPriority {
    ForegroundInteractive = 0,
    BackgroundBatch = 1,
    #[serde(other)]
    Unknown = 2,
}

#[derive(Debug, Clone, Serialize, Deserialize, uniffi::Record)]
#[serde(default)]
pub struct DomSelectorConfig {
    pub schema_version: u32,
    pub prompt_input_selectors: Vec<String>,
    pub send_button_selectors: Vec<String>,
    pub stop_button_selectors: Vec<String>,
    pub assistant_bubble_selectors: Vec<String>,
    pub expand_button_texts: Vec<String>,
}

impl Default for DomSelectorConfig {
    fn default() -> Self {
        Self {
            schema_version: 1,
            prompt_input_selectors: vec![
                "textarea[placeholder*='Message']".into(),
                "div[contenteditable='true'][role='textbox']".into(),
                "textarea".into(),
            ],
            send_button_selectors: vec![
                "button[aria-label*='Send']".into(),
                "button[type='submit']".into(),
            ],
            stop_button_selectors: vec![
                "button[aria-label*='Stop']".into(),
                "button[data-testid*='stop']".into(),
            ],
            assistant_bubble_selectors: vec![
                "[data-role='assistant']".into(),
                ".prose".into(),
            ],
            expand_button_texts: vec!["Show more".into(), "Expand".into()],
        }
    }
}

#[derive(Debug, Clone, Default, Serialize, Deserialize, uniffi::Record)]
#[serde(default)]
pub struct SyncMutation {
    pub op_id: String,
    pub entity_key: String,
    pub client_seq: u64,
    pub payload_gzip_b64: Option<String>,
    pub is_tombstone: bool,
    pub sha256_hex: String,
}


#[derive(Debug, Clone, Default, Serialize, Deserialize, uniffi::Record)]
#[serde(default)]
pub struct SyncResponse {
    pub server_seq: u64,
    pub accepted_op_ids: Vec<String>,
    pub manifest: HashMap<String, u64>,
    pub selector_config: Option<DomSelectorConfig>,
}

