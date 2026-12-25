package com.scrabblelens.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.scrabblelens.app.camera.PhotoLoader
import com.scrabblelens.app.camera.toRgbImage
import com.scrabblelens.app.data.Game
import com.scrabblelens.app.data.Store
import com.scrabblelens.app.game.Board
import com.scrabblelens.app.game.Cell
import com.scrabblelens.app.game.LetterValues
import com.scrabblelens.app.game.Lexicon
import com.scrabblelens.app.game.MoveAnalyzer
import com.scrabblelens.app.game.MoveFinder
import com.scrabblelens.app.game.MoveResult
import com.scrabblelens.app.game.Suggestion
import com.scrabblelens.app.game.Tile
import com.scrabblelens.app.vision.BoardLocation
import com.scrabblelens.app.vision.BoardLocator
import com.scrabblelens.app.vision.BoardReader
import com.scrabblelens.app.vision.LetterReader
import com.scrabblelens.app.vision.Point
import com.scrabblelens.app.vision.compareBoards
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The move being checked before it counts. */
data class Review(
    val previous: Board,
    val next: Board,
    val values: LetterValues,
    /** Tiles read with low confidence and not yet checked by the user. */
    val uncertain: Set<Cell> = emptySet(),
    /** Blanks whose letter the user still has to choose. */
    val blanks: Set<Cell> = emptySet(),
    val missing: Set<Cell> = emptySet(),
    val different: Set<Cell> = emptySet(),
    /** The starting position of a game joined in the middle: nothing is scored. */
    val baseline: Boolean = false,
) {
    val move: MoveResult = MoveAnalyzer.analyze(previous, next, values)
    val newTiles: Set<Cell> get() = next.tiles.keys - previous.tiles.keys
    val canConfirm: Boolean
        get() = blanks.isEmpty() && if (baseline) !next.isEmpty else move is MoveResult.Play
}

sealed interface Screen {
    data object Game : Screen
    data class Camera(val busy: Boolean = false, val failed: Boolean = false) : Screen
    /** The user marks the grid corners, in pixels of the photo. */
    data class Corners(val corners: List<Point>, val busy: Boolean = false) : Screen
    data class Check(val review: Review) : Screen
    data object Settings : Screen
    /** Word suggestions; [results] is null until the search has run for the current rack. */
    data class Suggest(
        val busy: Boolean = false,
        val results: List<Suggestion>? = null,
        val selected: Int = 0,
    ) : Screen
}

data class GameUiState(
    val game: Game?,
    val values: LetterValues,
    val screen: Screen = Screen.Game,
    val photo: Bitmap? = null,
    /** A game joined in the middle, waiting for the photo of its board. */
    val joining: Game? = null,
    /** The current player's letters, forgotten when the turn ends so that nobody else sees them. */
    val rack: List<Char> = emptyList(),
)

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val _state = MutableStateFlow(GameUiState(store.game, store.letterValues))
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private val reader by lazy { BoardReader(LetterReader(app.assets.open("letters.bin"))) }
    private val finder by lazy { MoveFinder(Lexicon(app.assets.open("words.bin"))) }
    private var searchJob: Job? = null
    private var scanJob: Job? = null
    private var location: BoardLocation? = null

    private val board: Board get() = _state.value.game?.board ?: Board.EMPTY

    fun startGame(players: List<String>) = setGame(Game(players))

    /** Joins a game in the middle: [game] has the points so far, its board comes from a photo. */
    fun joinGame(game: Game) {
        _state.update { it.copy(joining = game) }
        openCamera()
    }

    fun endGame() = setGame(null)
    fun pass() = _state.value.game?.let { setGame(it.pass()) } ?: Unit
    fun undo() = _state.value.game?.let { setGame(it.undo()) } ?: Unit

    private fun setGame(game: Game?) {
        store.game = game
        _state.update { GameUiState(game, it.values) }
    }

    /** Counts from the next move on: points already given stay. */
    fun setLetterValues(values: LetterValues) {
        store.letterValues = values
        _state.update { it.copy(values = values) }
    }

    fun openSettings() = show(Screen.Settings)
    fun openCamera() = show(Screen.Camera())
    fun enterByHand() = show(Screen.Check(Review(board, board, _state.value.values)))

    fun openSuggestions() = show(Screen.Suggest())

    fun setRack(rack: List<Char>) {
        searchJob?.cancel()
        _state.update { it.copy(rack = rack.take(MoveAnalyzer.RACK_SIZE), screen = Screen.Suggest()) }
    }

    fun findWords() {
        val state = _state.value
        show(Screen.Suggest(busy = true))
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val found = withContext(Dispatchers.Default) {
                finder.find(board, state.rack, state.values) { !isActive }
            }
            show(Screen.Suggest(results = found))
        }
    }

    fun selectSuggestion(index: Int) = _state.update { state ->
        val screen = state.screen as? Screen.Suggest ?: return@update state
        state.copy(screen = screen.copy(selected = index))
    }

    /** Takes the selected suggestion to the usual check before it counts. */
    fun playSuggestion() {
        val screen = _state.value.screen as? Screen.Suggest ?: return
        val move = screen.results?.getOrNull(screen.selected) ?: return
        val next = move.placed.entries.fold(board) { b, (cell, tile) -> b.with(cell, tile) }
        show(Screen.Check(Review(board, next, _state.value.values)))
    }

    private fun show(screen: Screen) = _state.update { it.copy(screen = screen) }

    fun back() {
        scanJob?.cancel()
        searchJob?.cancel()
        _state.update { it.copy(screen = Screen.Game, photo = null) }
    }

    /** The camera could not save a picture. */
    fun photoFailed() = show(Screen.Camera(failed = true))
    fun photoStarted() = show(Screen.Camera(busy = true))

    fun scan(uri: Uri) {
        scanJob?.cancel()
        show(Screen.Camera(busy = true))
        scanJob = viewModelScope.launch {
            try {
                val photo = withContext(Dispatchers.IO) { PhotoLoader.load(getApplication(), uri) }
                _state.update { it.copy(photo = photo) }
                val found = withContext(Dispatchers.Default) { BoardLocator.locate(photo.toRgbImage()) }
                location = found
                if (found == null || found.confidence < BoardLocator.MIN_CONFIDENCE) {
                    show(Screen.Corners(defaultCorners(photo)))
                } else {
                    read(photo, found)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                photoFailed()
            }
        }
    }

    private suspend fun read(photo: Bitmap, location: BoardLocation) {
        val previous = board
        val result = withContext(Dispatchers.Default) {
            compareBoards(previous, reader.read(photo.toRgbImage(), location, previous))
        }
        show(Screen.Check(Review(
            previous = previous,
            next = result.next,
            values = _state.value.values,
            uncertain = result.added.filterValues { it.letter != null && it.confidence < SURE }.keys,
            blanks = result.blanks,
            missing = result.missing,
            different = result.different.keys,
            baseline = _state.value.joining != null,
        )))
    }

    fun fixGrid() {
        val photo = _state.value.photo ?: return
        show(Screen.Corners(location?.corners ?: defaultCorners(photo)))
    }

    fun moveCorner(index: Int, to: Point) = _state.update { state ->
        val screen = state.screen as? Screen.Corners ?: return@update state
        state.copy(screen = screen.copy(corners = screen.corners.mapIndexed { i, p -> if (i == index) to else p }))
    }

    fun readWithCorners() {
        val photo = _state.value.photo ?: return
        val screen = _state.value.screen as? Screen.Corners ?: return
        show(screen.copy(busy = true))
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val found = withContext(Dispatchers.Default) { BoardLocator.refine(photo.toRgbImage(), screen.corners) }
            if (found == null) show(screen) else { location = found; read(photo, found) }
        }
    }

    private fun defaultCorners(photo: Bitmap): List<Point> {
        val side = minOf(photo.width, photo.height) * 0.7
        val x = (photo.width - side) / 2
        val y = (photo.height - side) / 2
        return listOf(Point(x, y), Point(x + side, y), Point(x + side, y + side), Point(x, y + side))
    }

    /** Corrects one new square; null removes the tile. Confirmed tiles stay as they are. */
    fun setTile(cell: Cell, tile: Tile?) = _state.update { state ->
        val review = (state.screen as? Screen.Check)?.review ?: return@update state
        if (review.previous[cell] != null) return@update state
        state.copy(screen = Screen.Check(review.copy(
            next = review.next.with(cell, tile),
            uncertain = review.uncertain - cell,
            blanks = review.blanks - cell,
        )))
    }

    fun confirm() {
        val review = (_state.value.screen as? Screen.Check)?.review ?: return
        if (!review.canConfirm) return
        if (review.baseline) {
            _state.value.joining?.let { setGame(it.copy(startBoard = review.next)) }
            return
        }
        val move = review.move as? MoveResult.Play ?: return
        _state.value.game?.let { setGame(it.play(review.next, move)) }
    }

    private companion object {
        const val SURE = 0.85
    }
}
