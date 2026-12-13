package com.earnwithskills.youtubeautomate.plugins

import com.earnwithskills.youtubeautomate.agent.Draft
import com.earnwithskills.youtubeautomate.agent.Scene
import java.io.File

/*
 * Every step of the agent is a plugin. To use another service, write a new class
 * for one interface and change one line in agent/Agent.kt.
 */

data class ScriptRequest(
    val researchNotes: String,
    val topicAreas: String,
    val language: String,
    val isShort: Boolean,
    val seconds: Int,
    val ownAngle: String,
    val pastTitles: List<String>
)

interface ResearchPlugin { suspend fun research(topicAreas: List<String>, accessToken: String): String }
interface ScriptPlugin { suspend fun write(request: ScriptRequest): Draft }
interface VoicePlugin { suspend fun speak(scenes: List<Scene>, language: String, dir: File): List<File> }
interface VisualPlugin { suspend fun frames(scenes: List<Scene>, width: Int, height: Int, dir: File): List<File> }
interface VideoPlugin { suspend fun render(frames: List<File>, audio: List<File>, output: File): File }

data class UploadOptions(val privacy: String, val madeForKids: Boolean, val syntheticMedia: Boolean)

interface UploadPlugin { suspend fun upload(draft: Draft, options: UploadOptions, accessToken: String): String }
