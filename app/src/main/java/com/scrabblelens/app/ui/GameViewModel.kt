package com.scrabblelens.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.scrabblelens.app.R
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
import com.scrabblelens.app.live.Speaker
import com.scrabblelens.app.live.SpeechStatus
import com.scrabblelens.app.scan.Review
import com.scrabblelens.app.scan.ScanQueue
import com.scrabblelens.app.vision.BoardLocation
import com.scrabblelens.app.vision.BoardLocator
import com.scrabblelens.app.vision.BoardReader
import com.scrabblelens.app.vision.LetterReader
import com.scrabblelens.app.vision.Point
import com.scrabblelens.app.vision.RgbImage
import com.scrabblelens.app.vision.compareBoards
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Game : Screen
    data class Camera(val busy: Boolean = false, val failed: Boolean = false) : Screen
    /** The user marks the grid corners, in pixels of the photo. */
    data class Corners(val corners: List<Point>, val busy: Boolean = false) : Screen
    data class Check(val review: Review) : Screen
    /** The camera watches the board and waits for the OK sign. */
    data object Live : Screen
    data object Settings : Screen
    /** Word suggestions; [results] is null until the search has run for the current rack. */
    data class Suggest(
        val busy: Boolean = false,
        val results: List<Suggestion>? = null,
        val selected: Int = 0,
    ) : Screen
}

/** Why the first photo in the queue waits for the user. */
sealed interface ScanProblem {
    /** Something about the move is in doubt. [corners]: where the grid is in the photo. */
    data class Check(val review: Review, val corners: List<Point>) : ScanProblem
    data object BoardNotFound : ScanProblem
    data object Unreadable : ScanProblem
}

/** A move that counted without being confirmed; it can be taken back until the next change. */
data class CountedMove(val player: String, val move: MoveResult.Play, val problem: ScanProblem.Check)

/** The live mode, from opening its screen until leaving it; checking a move is a part of it. */
data class LiveState(
    /** Counts requested photos: the screen takes one whenever this grows. */
    val shots: Int = 0,
    /** A photo was requested but isn't in the queue yet. */
    val capturing: Boolean = false,
    /** Null until a voice was found or all failed. */
    val speech: SpeechStatus? = null,
)

data class GameUiState(
    val game: Game?,
    val values: LetterValues,
    /** Count clear moves without asking. */
    val autoCount: Boolean,
    val screen: Screen = Screen.Game,
    val photo: Bitmap? = null,
    /** A game joined in the middle, waiting for the photo of its board. */
    val joining: Game? = null,
    /** The current player's letters, forgotten when the turn ends so that nobody else sees them. */
    val rack: List<Char> = emptyList(),
    /** Photos not settled yet. While there are any, the next player's turn can't begin. */
    val scans: Int = 0,
    val problem: ScanProblem? = null,
    val counted: CountedMove? = null,
    val live: LiveState? = null,
) {
    /** Where the user returns to from any other screen of the game. */
    val home: Screen get() = if (live != null) Screen.Live else Screen.Game
}

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val queue = ScanQueue(File(app.filesDir, "scans"))
    private val _state = MutableStateFlow(GameUiState(store.game, store.letterValues, store.autoCount))
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private val reader by lazy { BoardReader(LetterReader(app.assets.open("letters.bin"))) }
    private val lexicon by lazy { Lexicon(app.assets.open("words.bin")) }
    private val finder by lazy { MoveFinder(lexicon) }
    private var searchJob: Job? = null
    /** Work the user is waiting for: loading a photo or reading it with given corners. */
    private var scanJob: Job? = null
    /** Reads the queue in the background. */
    private var queueJob: Job? = null
    /** Grid corners in the photo of a game being joined. */
    private var joiningCorners: List<Point>? = null
    private var speaker: Speaker? = null
    /** In the live mode, an unclear photo is taken once more before the user is asked. */
    private var mayRetry = false
    /** The next photo replaces the first one in the queue. */
    private var retake = false

    private val board: Board get() = _state.value.game?.board ?: Board.EMPTY

    init {
        if (_state.value.game == null) queue.clear()
        _state.update { it.copy(scans = queue.size) }
        viewModelScope.launch(Dispatchers.Default) { lexicon } // ready before it is needed
        readQueue() // photos left from before the app was closed
    }

    fun startGame(players: List<String>) = beginGame(Game(players))

    /** Joins a game in the middle: [game] has the points so far, its board comes from a photo. */
    fun joinGame(game: Game) {
        _state.update { it.copy(joining = game) }
        openCamera()
    }

    fun endGame() = beginGame(null)
    fun pass() = whenSettled { game ->
        val next = game.pass()
        setGame(next)
        if (_state.value.live != null) speaker?.say(R.string.speech_pass, next.players[next.currentPlayer])
    }

    fun undo() = whenSettled { game -> setGame(game.undo()) }

    /** Turns happen in order: nothing else changes the game while photos are waiting. */
    private fun whenSettled(action: (Game) -> Unit) {
        if (_state.value.scans == 0 && _state.value.live?.capturing != true) _state.value.game?.let(action)
    }

    private fun beginGame(game: Game?) {
        queueJob?.cancel()
        queue.clear()
        _state.update { it.copy(live = null) }
        setGame(game)
    }

    private fun setGame(game: Game?) {
        store.game = game
        _state.update {
            GameUiState(game, it.values, it.autoCount, screen = it.home, scans = queue.size, live = it.live)
        }
    }

    /** Counts from the next move on: points already given stay. */
    fun setLetterValues(values: LetterValues) {
        store.letterValues = values
        _state.update { it.copy(values = values) }
    }

    fun setAutoCount(on: Boolean) {
        store.autoCount = on
        _state.update { it.copy(autoCount = on) }
    }

    fun openSettings() = show(Screen.Settings)

    fun openCamera() {
        retake = false
        show(Screen.Camera())
    }

    fun enterByHand() = whenSettled { show(Screen.Check(newReview(board))) }

    private fun newReview(next: Board) = Review(board, next, _state.value.values, lexicon)

    fun openSuggestions() = whenSettled { show(Screen.Suggest()) }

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
        show(Screen.Check(newReview(next)))
    }

    private fun show(screen: Screen) = _state.update { it.copy(screen = screen) }

    fun back() {
        scanJob?.cancel()
        searchJob?.cancel()
        retake = false
        _state.update {
            // Back leaves the live mode only from its own screen
            val live = if (it.screen == Screen.Live) null else it.live
            it.copy(live = live).run { copy(screen = home, photo = null) }
        }
    }

    // --- Live mode ------------------------------------------------------------------------

    fun openLive() {
        if (_state.value.game == null) return
        _state.update { it.copy(live = LiveState(), screen = Screen.Live) }
        // Created anew each time: a missing voice may be installed by now
        speaker?.close()
        speaker = Speaker(getApplication()) { status ->
            _state.update { it.copy(live = it.live?.copy(speech = status)) }
        }.apply { say(R.string.speech_ready) } // so that the user hears at once whether it works
    }

    /** The OK sign or the button: asks the screen for a photo. */
    fun liveCapture() {
        val state = _state.value
        if (state.live == null || state.live.capturing || state.scans > 0) return
        mayRetry = true
        requestShot()
    }

    private fun requestShot() = _state.update {
        it.copy(live = it.live?.let { live -> live.copy(shots = live.shots + 1, capturing = true) })
    }

    fun livePhotoFailed() {
        _state.update { it.copy(live = it.live?.copy(capturing = false)) }
        speaker?.say(R.string.speech_photo_failed)
    }

    fun livePhoto(uri: Uri) {
        if (_state.value.live == null) {
            PhotoLoader.deleteCapture(uri)
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { PhotoLoader.open(getApplication(), uri).use(queue::add) }
                _state.update { it.copy(scans = queue.size, live = it.live?.copy(capturing = false)) }
                readQueue()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                livePhotoFailed()
            } finally {
                PhotoLoader.deleteCapture(uri)
            }
        }
    }

    /**
     * What the live mode does with an unclear photo before asking the user: nothing new on the
     * board is only said, and a doubtful reading gets a second photo. False if the user must look.
     */
    private fun settleLive(problem: ScanProblem): Boolean {
        if (_state.value.live == null) return false
        val review = (problem as? ScanProblem.Check)?.review
        val boardAgrees = review != null && review.missing.isEmpty() && review.different.isEmpty()
        val nothingNew = boardAgrees && review.blanks.isEmpty() && review.move is MoveResult.NoNewTiles
        val readWell = boardAgrees && review.uncertain.isEmpty() &&
            (review.blanks.isNotEmpty() || review.move is MoveResult.Play)
        val retry = !nothingNew && !readWell && mayRetry
        if (!nothingNew && !retry) return false

        queue.dropHead()
        _state.update { it.copy(scans = queue.size) }
        mayRetry = false
        if (retry) requestShot() else speaker?.say(R.string.speech_nothing_new)
        return true
    }

    private fun sayProblem(problem: ScanProblem) {
        val review = (problem as? ScanProblem.Check)?.review
        when {
            review == null -> speaker?.say(R.string.speech_no_board)
            review.blanks.isNotEmpty() -> speaker?.say(R.string.speech_blank)
            review.unknownWords.isNotEmpty() ->
                speaker?.sayUnknown(review.unknownWords)
            else -> speaker?.say(R.string.speech_check)
        }
    }

    private fun sayMove(move: MoveResult.Play, game: Game) {
        if (_state.value.live == null) return
        speaker?.sayMove(move, game.players[game.currentPlayer].takeIf { game.players.size > 1 })
    }

    override fun onCleared() {
        speaker?.close()
    }

    // --- Photos ---------------------------------------------------------------------------

    /** The camera could not save a picture. */
    fun photoFailed() = show(Screen.Camera(failed = true))
    fun photoStarted() = show(Screen.Camera(busy = true))

    /** A new photo: it joins the queue and the user can move on. */
    fun scan(uri: Uri) {
        if (_state.value.screen !is Screen.Camera) { // left the camera in the meantime
            PhotoLoader.deleteCapture(uri)
            return
        }
        show(Screen.Camera(busy = true))
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                if (_state.value.joining != null) {
                    readStartBoard(uri)
                } else {
                    val replace = retake
                    // Leaving now must not separate the stored photo from the state
                    withContext(NonCancellable) {
                        withContext(Dispatchers.IO) {
                            PhotoLoader.open(getApplication(), uri).use {
                                if (replace) queue.replaceHead(it) else queue.add(it)
                            }
                        }
                        retake = false
                        _state.update {
                            it.copy(
                                screen = it.home,
                                scans = queue.size,
                                problem = if (replace) null else it.problem,
                            )
                        }
                    }
                    readQueue()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                photoFailed()
            } finally {
                PhotoLoader.deleteCapture(uri)
            }
        }
    }

    /** Reads waiting photos one by one, until one needs the user. */
    private fun readQueue() {
        if (queueJob?.isActive == true) return
        queueJob = viewModelScope.launch {
            while (true) {
                val before = _state.value.game ?: break
                if (_state.value.problem != null) break
                val photo = queue.head() ?: break
                val problem = try {
                    readPhoto(photo, before.board)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    ScanProblem.Unreadable
                } catch (_: OutOfMemoryError) {
                    ScanProblem.Unreadable
                }
                settle(before, problem)
            }
        }
    }

    private suspend fun readPhoto(file: File, previous: Board): ScanProblem = withContext(Dispatchers.Default) {
        val image = PhotoLoader.load(getApplication(), Uri.fromFile(file)).toRgbImage()
        val found = BoardLocator.locate(image)
        if (found == null || found.confidence < BoardLocator.MIN_CONFIDENCE) ScanProblem.BoardNotFound
        else check(image, found, previous)
    }

    private fun check(image: RgbImage, found: BoardLocation, previous: Board, baseline: Boolean = false) =
        ScanProblem.Check(
            Review.of(
                previous, compareBoards(previous, reader.read(image, found, previous)),
                _state.value.values, lexicon, baseline,
            ),
            found.corners,
        )

    /** Counts a clear move and keeps the screen as it is; anything else waits for the user. */
    private fun settle(game: Game, problem: ScanProblem) {
        val review = (problem as? ScanProblem.Check)?.review
        val move = review?.move
        // In the live mode the OK sign is the go-ahead
        val mayCount = _state.value.autoCount || _state.value.live != null
        if (mayCount && review != null && review.isCertain && move is MoveResult.Play) {
            val next = game.play(review.next, move)
            store.game = next
            queue.headCounted()
            _state.update {
                it.copy(
                    game = next,
                    rack = emptyList(),
                    scans = queue.size,
                    counted = CountedMove(game.players[game.currentPlayer], move, problem),
                )
            }
            sayMove(move, next)
        } else if (!settleLive(problem)) {
            // The last counted move can still be taken back: a wrong one often shows up only now
            _state.update { it.copy(problem = problem) }
            if (_state.value.live != null) sayProblem(problem)
            val open = !_state.value.autoCount && problem != ScanProblem.Unreadable
            if (open && _state.value.screen == Screen.Game) openProblem()
        }
    }

    /** Takes the move that just counted back and lets the user check it. */
    fun takeBackCounted() {
        val counted = _state.value.counted ?: return
        val game = _state.value.game?.undo() ?: return
        queueJob?.cancel()
        queueJob = null
        store.game = game
        val waiting = queue.takeBack()
        _state.update {
            it.copy(
                game = game,
                scans = queue.size,
                counted = null,
                problem = if (waiting) counted.problem else null,
            )
        }
        readQueue()
    }

    /** Shows what the first photo needs: a check of the move, or the corners of the grid. */
    fun openProblem() {
        when (val problem = _state.value.problem) {
            is ScanProblem.Check -> show(Screen.Check(problem.review.copy(values = _state.value.values)))
            ScanProblem.BoardNotFound -> openCorners(null)
            ScanProblem.Unreadable -> scanAgain()
            null -> Unit
        }
    }

    /** Gives up the first photo; its move doesn't count. */
    fun discardPhoto() {
        if (_state.value.problem == null) return
        queue.dropHead()
        _state.update { it.copy(screen = it.home, photo = null, problem = null, scans = queue.size) }
        readQueue()
    }

    fun scanAgain() {
        retake = _state.value.problem != null
        show(Screen.Camera())
    }

    fun fixGrid() {
        val problem = _state.value.problem as? ScanProblem.Check
        openCorners(problem?.corners ?: joiningCorners)
    }

    private fun openCorners(corners: List<Point>?) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val photo = _state.value.photo ?: queue.head()?.let { file ->
                try {
                    withContext(Dispatchers.IO) { PhotoLoader.load(getApplication(), Uri.fromFile(file)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            } ?: return@launch
            _state.update { it.copy(photo = photo, screen = Screen.Corners(corners ?: defaultCorners(photo))) }
        }
    }

    fun moveCorner(index: Int, to: Point) = _state.update { state ->
        val screen = state.screen as? Screen.Corners ?: return@update state
        state.copy(screen = screen.copy(corners = screen.corners.mapIndexed { i, p -> if (i == index) to else p }))
    }

    fun readWithCorners() {
        val photo = _state.value.photo ?: return
        val screen = _state.value.screen as? Screen.Corners ?: return
        val joining = _state.value.joining != null
        val previous = board
        show(screen.copy(busy = true))
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val checked = withContext(Dispatchers.Default) {
                val image = photo.toRgbImage()
                BoardLocator.refine(image, screen.corners)?.let { check(image, it, previous, joining) }
            }
            when {
                checked == null -> show(screen)
                joining -> showStartBoard(checked)
                else -> _state.update {
                    it.copy(problem = checked, photo = null, screen = Screen.Check(checked.review))
                }
            }
        }
    }

    /** The photo for joining a game: the user waits for it, and always checks it. */
    private suspend fun readStartBoard(uri: Uri) {
        val photo = withContext(Dispatchers.IO) { PhotoLoader.load(getApplication(), uri) }
        _state.update { it.copy(photo = photo) }
        val checked = withContext(Dispatchers.Default) {
            val image = photo.toRgbImage()
            BoardLocator.locate(image)?.takeIf { it.confidence >= BoardLocator.MIN_CONFIDENCE }
                ?.let { check(image, it, Board.EMPTY, baseline = true) }
        }
        if (checked == null) show(Screen.Corners(defaultCorners(photo))) else showStartBoard(checked)
    }

    private fun showStartBoard(checked: ScanProblem.Check) {
        joiningCorners = checked.corners
        show(Screen.Check(checked.review))
    }

    private fun defaultCorners(photo: Bitmap): List<Point> {
        val side = minOf(photo.width, photo.height) * 0.7
        val x = (photo.width - side) / 2
        val y = (photo.height - side) / 2
        return listOf(Point(x, y), Point(x + side, y), Point(x + side, y + side), Point(x, y + side))
    }

    // --- Checking a move ------------------------------------------------------------------

    fun setTile(cell: Cell, tile: Tile?) = _state.update { state ->
        val review = (state.screen as? Screen.Check)?.review?.withTile(cell, tile) ?: return@update state
        state.copy(
            screen = Screen.Check(review),
            // Keep the corrections when the user leaves and comes back
            problem = (state.problem as? ScanProblem.Check)?.copy(review = review) ?: state.problem,
        )
    }

    fun confirm() {
        val state = _state.value
        val review = (state.screen as? Screen.Check)?.review ?: return
        if (!review.canConfirm) return
        if (review.baseline) {
            state.joining?.let { beginGame(it.copy(startBoard = review.next)) }
            return
        }
        val move = review.move as? MoveResult.Play ?: return
        val game = state.game ?: return
        if (state.problem != null) queue.dropHead()
        val next = game.play(review.next, move)
        setGame(next)
        sayMove(move, next)
        readQueue()
    }
}
