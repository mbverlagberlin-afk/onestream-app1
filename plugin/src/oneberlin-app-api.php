<?php
/**
 * Plugin Name: OneBerlin App-Schnittstelle
 * Description: Liefert der App OneBerlinMusic (früher Klangblick) das laufende Programm mit Titel, Künstler, Album und Cover sowie den Sendeplan und enthält den Web-Player der Seite /stream/. Liest die Metadaten der Mediathek-Dateien, die auch Radio und Streaming nutzen.
 * Version: 2.0.1
 * Author: MB Verlag & Media Sounds – OneBerlin
 */
if ( ! defined( 'ABSPATH' ) ) {
	exit;
}
define( 'OBAPI_VERSION', '2.0.1' );

function obapi_first_meta( $id, $pattern ) {
	$all = get_post_meta( $id );
	foreach ( $all as $k => $vals ) {
		if ( preg_match( $pattern, $k ) && isset( $vals[0] ) ) {
			$v = maybe_unserialize( $vals[0] );
			if ( is_scalar( $v ) && '' !== trim( (string) $v ) ) {
				return trim( (string) $v );
			}
		}
	}
	return '';
}

function obapi_term( $id, $needle ) {
	foreach ( get_object_taxonomies( 'attachment' ) as $tax ) {
		if ( false !== stripos( $tax, $needle ) ) {
			$t = wp_get_object_terms( $id, $tax, array( 'fields' => 'names' ) );
			if ( ! is_wp_error( $t ) && $t ) {
				return $t[0];
			}
		}
	}
	return '';
}

function obapi_cover_url( $v ) {
	if ( '' === $v ) {
		return '';
	}
	if ( ctype_digit( (string) $v ) ) {
		$u = wp_get_attachment_image_url( (int) $v, 'large' );
		return $u ? $u : '';
	}
	return preg_match( '#^https://#', $v ) ? $v : '';
}

/** Kuratierte Musikeinträge (obs_track) über die Mediathek-Datei finden. */
function obapi_curated( $att_id ) {
	$q = get_posts( array( 'post_type' => 'obs_track', 'post_status' => 'publish', 'posts_per_page' => 1, 'meta_key' => '_obs_file', 'meta_value' => (string) $att_id, 'fields' => 'ids' ) );
	return $q ? (int) $q[0] : 0;
}

function obapi_track_post( $pid ) {
	$att    = (int) get_post_meta( $pid, '_obs_file', true );
	$genres = wp_get_object_terms( $pid, 'obs_genre', array( 'fields' => 'names' ) );
	$thumb  = get_post_thumbnail_id( $pid );
	$cover  = $thumb ? (string) wp_get_attachment_image_url( $thumb, 'large' ) : '';
	$len    = 0;
	if ( $att ) {
		$m = wp_get_attachment_metadata( $att );
		$len = (int) ( $m['length'] ?? 0 );
	}
	return array(
		'id'      => $pid,
		'file_id' => $att,
		'title'   => html_entity_decode( get_the_title( $pid ), ENT_QUOTES, 'UTF-8' ),
		'artist'  => (string) get_post_meta( $pid, '_obs_artist', true ),
		'album'   => (string) get_post_meta( $pid, '_obs_album', true ),
		'no'      => (int) get_post_meta( $pid, '_obs_trackno', true ),
		'year'    => (string) get_post_meta( $pid, '_obs_year', true ),
		'genres'  => is_wp_error( $genres ) ? array() : $genres,
		'cover'   => $cover,
		'url'     => $att ? (string) wp_get_attachment_url( $att ) : '',
		'length'  => $len,
	);
}

/** Metadaten einer Audiodatei aus der Mediathek. */
function obapi_track( $id ) {
	$ck = 'obapi_t_' . (int) $id;
	$hit = get_transient( $ck );
	if ( is_array( $hit ) ) {
		return $hit;
	}
	$out = obapi_track_uncached( $id );
	set_transient( $ck, $out, HOUR_IN_SECONDS );
	return $out;
}

function obapi_track_uncached( $id ) {
	$pid = obapi_curated( $id );
	if ( $pid ) {
		$t = obapi_track_post( $pid );
		return array( 'id' => $id, 'title' => $t['title'], 'artist' => $t['artist'], 'album' => $t['album'], 'genre' => implode( ', ', $t['genres'] ), 'cover' => $t['cover'] );
	}
	$post = get_post( $id );
	if ( ! $post || 'attachment' !== $post->post_type ) {
		return array();
	}
	$id3 = wp_get_attachment_metadata( $id );
	$title = obapi_first_meta( $id, '/(^|_)(track_?)?(title|titel|song)(_|$)/i' );
	$artist = obapi_first_meta( $id, '/(artist|kuenstler|künstler|interpret)/i' );
	$album  = obapi_first_meta( $id, '/album/i' );
	$genre  = obapi_first_meta( $id, '/(genre)/i' );
	$cover  = obapi_first_meta( $id, '/(cover|artwork)/i' );
	if ( '' === $artist ) {
		$artist = obapi_term( $id, 'artist' ) ?: obapi_term( $id, 'kuenstler' );
	}
	if ( '' === $album ) {
		$album = obapi_term( $id, 'album' );
	}
	if ( '' === $genre ) {
		$genre = obapi_term( $id, 'genre' );
	}
	if ( '' === $title ) {
		$title = $post->post_title;
	}
	if ( '' === $artist && ! empty( $id3['artist'] ) ) {
		$artist = $id3['artist'];
	}
	if ( '' === $album && ! empty( $id3['album'] ) ) {
		$album = $id3['album'];
	}
	$url = obapi_cover_url( $cover );
	if ( '' === $url ) {
		$thumb = get_post_thumbnail_id( $id );
		if ( $thumb ) {
			$url = (string) wp_get_attachment_image_url( $thumb, 'large' );
		}
	}
	return array(
		'id'     => $id,
		'title'  => $title,
		'artist' => $artist,
		'album'  => $album,
		'genre'  => $genre,
		'cover'  => $url,
	);
}

function obapi_token_id( $src ) {
	if ( ! preg_match( '#/audio/([A-Za-z0-9_-]+)$#', (string) $src, $m ) ) {
		return 0;
	}
	$raw = base64_decode( strtr( $m[1], '-_', '+/' ) );
	return $raw && preg_match( '/^(\d+)\./', $raw, $n ) ? (int) $n[1] : 0;
}

add_action( 'rest_api_init', function () {
	register_rest_route( 'oneberlin-app/v1', '/now', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function () {
			$res  = rest_do_request( new WP_REST_Request( 'GET', '/oneradio/v1/now' ) );
			$data = $res->get_data();
			if ( ! is_array( $data ) ) {
				return new WP_REST_Response( array( 'show' => '', 'current' => null, 'next' => array() ), 200 );
			}
			$add = function ( $item ) {
				if ( ! is_array( $item ) ) {
					return $item;
				}
				$id = obapi_token_id( $item['src'] ?? '' );
				$item['meta'] = $id ? obapi_track( $id ) : new stdClass();
				return $item;
			};
			$data['current'] = isset( $data['current'] ) ? $add( $data['current'] ) : null;
			$data['next']    = array_map( $add, (array) ( $data['next'] ?? array() ) );
			$resp = new WP_REST_Response( $data, 200 );
			$resp->header( 'Cache-Control', 'no-store' );
			return $resp;
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/login', array(
		'methods'             => 'POST',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$u = wp_authenticate( sanitize_text_field( (string) $r->get_param( 'user' ) ), (string) $r->get_param( 'pass' ) );
			if ( is_wp_error( $u ) ) {
				return new WP_REST_Response( array( 'error' => 'Anmeldung fehlgeschlagen. Bitte Benutzername/E-Mail und Passwort prüfen.' ), 401 );
			}
			return array( 'token' => obapi_make_token( $u->ID ), 'name' => $u->display_name, 'plan' => obapi_plan( $u->ID ) );
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/me', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$uid = obapi_auth( $r );
			if ( ! $uid ) {
				return new WP_REST_Response( array( 'error' => 'Bitte anmelden.' ), 401 );
			}
			$u = get_userdata( $uid );
			$keys = array();
			foreach ( get_user_meta( $uid ) as $k => $v ) {
				if ( preg_match( '/(plan|premium|abo|tier|stufe|obs|onestream|subscr)/i', $k ) ) {
					$keys[ $k ] = mb_substr( (string) $v[0], 0, 120 );
				}
			}
			return array( 'name' => $u->display_name, 'plan' => obapi_plan( $uid ), 'plan_meta' => $keys );
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/catalog', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$logged = (bool) obapi_auth( $r );
			$data   = get_transient( 'obapi_catalog_v4' );
			if ( ! is_array( $data ) ) {
				$tracks = array();
				$albums = get_posts( array( 'post_type' => 'obs_album', 'post_status' => 'publish', 'posts_per_page' => 200, 'orderby' => 'date', 'order' => 'DESC' ) );
				foreach ( $albums as $al ) {
					$ids = get_post_meta( $al->ID, '_obs_album_tracks', true );
					$ids = is_array( $ids ) ? array_map( 'intval', $ids ) : array();
					if ( ! $ids ) {
						continue;
					}
					update_postmeta_cache( $ids );
					$thumb  = get_post_thumbnail_id( $al->ID );
					$cover  = $thumb ? (string) wp_get_attachment_image_url( $thumb, 'large' ) : '';
					$artist = (string) get_post_meta( $al->ID, '_obs_artist', true );
					$year   = (string) get_post_meta( $al->ID, '_obs_year', true );
					$name   = html_entity_decode( get_the_title( $al ), ENT_QUOTES, 'UTF-8' );
					$n      = 0;
					foreach ( $ids as $tid ) {
						if ( 'obs_track' !== get_post_type( $tid ) || 'publish' !== get_post_status( $tid ) ) {
							continue;
						}
						$t = obapi_track_post( $tid );
						if ( '' === $t['url'] ) {
							continue;
						}
						$n++;
						$t['album']       = $name;
						$t['no']          = $n;
						$t['album_cover'] = $cover;
						if ( '' === $t['artist'] ) {
							$t['artist'] = $artist;
						}
						if ( '' === $t['year'] ) {
							$t['year'] = $year;
						}
						if ( '' === $t['cover'] ) {
							$t['cover'] = $cover;
						}
						$tracks[] = $t;
					}
				}
				$data = array( 'tracks' => $tracks, 'genres' => array_values( array_unique( array_merge( array(), ...array_map( function ( $t ) {
					return $t['genres'];
				}, $tracks ) ) ) ) );
				set_transient( 'obapi_catalog_v4', $data, 10 * MINUTE_IN_SECONDS );
			}
			$data['locked'] = false;
			$resp = new WP_REST_Response( $data, 200 );
			$resp->header( 'Cache-Control', 'no-store' );
			return $resp;
		},
	) );
} );

add_action( 'save_post', function () {
	delete_transient( 'obapi_catalog_v4' );
} );


/* ---------- Weitere Radiosender, im WordPress-Menü "App-Radiosender" pflegbar ---------- */
add_action( 'init', function () {
	register_post_type( 'obapp_station', array(
		'labels'       => array( 'name' => 'App-Radiosender', 'singular_name' => 'Radiosender', 'add_new' => 'Sender hinzufügen', 'add_new_item' => 'Radiosender hinzufügen', 'edit_item' => 'Radiosender bearbeiten', 'menu_name' => 'App-Radiosender' ),
		'public'       => false,
		'show_ui'      => true,
		'show_in_rest' => false,
		'menu_icon'    => 'dashicons-microphone',
		'supports'     => array( 'title', 'thumbnail', 'page-attributes' ),
	) );
} );

add_action( 'add_meta_boxes', function () {
	add_meta_box( 'obapp_station', 'Sender-Daten', function ( $post ) {
		wp_nonce_field( 'obapp_station', 'obapp_station_n' );
		$u = (string) get_post_meta( $post->ID, '_obapp_stream', true );
		$d = (string) get_post_meta( $post->ID, '_obapp_desc', true );
		echo '<p><label><strong>Stream-Adresse (https)</strong><br><input type="url" name="obapp_stream" value="' . esc_attr( $u ) . '" style="width:100%" placeholder="https://…/stream.mp3"></label></p>';
		echo '<p><label><strong>Kurzbeschreibung (z. B. Genre, Stadt)</strong><br><input type="text" name="obapp_desc" value="' . esc_attr( $d ) . '" style="width:100%"></label></p>';
		echo '<p>Das Logo des Senders setzt du rechts als „Beitragsbild“. Die Reihenfolge steuerst du über „Reihenfolge“ (Attribute).</p>';
	}, 'obapp_station', 'normal', 'high' );
} );

add_action( 'save_post_obapp_station', function ( $id ) {
	if ( ! isset( $_POST['obapp_station_n'] ) || ! wp_verify_nonce( $_POST['obapp_station_n'], 'obapp_station' ) || ! current_user_can( 'edit_post', $id ) ) {
		return;
	}
	update_post_meta( $id, '_obapp_stream', esc_url_raw( trim( (string) ( $_POST['obapp_stream'] ?? '' ) ) ) );
	update_post_meta( $id, '_obapp_desc', sanitize_text_field( (string) ( $_POST['obapp_desc'] ?? '' ) ) );
} );

/* ---------- Standard-Sender Berlin (erscheinen automatisch, eigene unter "App-Radiosender" kommen dazu) ---------- */
function obapi_default_stations() {
	return array(
		array( 'name' => 'radioeins', 'stream' => 'https://dispatcher.rndfnk.com/rbb/radioeins/live/mp3/mid', 'desc' => 'rbb · Pop & Alternative' ),
		array( 'name' => 'rbb 88.8', 'stream' => 'https://dispatcher.rndfnk.com/rbb/rbb888/live/mp3/mid', 'desc' => 'rbb · Hits aus Berlin' ),
		array( 'name' => 'rbb24 Inforadio', 'stream' => 'https://dispatcher.rndfnk.com/rbb/inforadio/live/mp3/mid', 'desc' => 'rbb · Nachrichten & Information' ),
		array( 'name' => 'Fritz', 'stream' => 'https://dispatcher.rndfnk.com/rbb/fritz/live/mp3/mid', 'desc' => 'rbb · Junges Radio' ),
		array( 'name' => '98.8 KISS FM', 'stream' => 'https://stream.kissfm.de/kissfm/mp3-128/internetradio/', 'desc' => 'Berlin · Hits' ),
		array( 'name' => 'JAM FM', 'stream' => 'https://stream.jam.fm/jamfm-live/mp3-128/internetradio/', 'desc' => 'Berlin · Dance & Charts' ),
		array( 'name' => '104.6 RTL', 'stream' => 'https://stream.104.6rtl.com/rtl-live/mp3-192/internetradio/', 'desc' => 'Berlin · Hits' ),
		array( 'name' => 'FluxFM', 'stream' => 'https://streams.fluxfm.de/live/mp3-320/audio/', 'desc' => 'Berlin · Indie & Alternative' ),
		array( 'name' => 'Deutschlandfunk Kultur', 'stream' => 'https://st02.sslstream.dlf.de/dlf/02/128/mp3/stream.mp3', 'desc' => 'Berlin · Kultur & Musik' ),
		array( 'name' => 'Deutschlandfunk Nova', 'stream' => 'https://st03.sslstream.dlf.de/dlf/03/128/mp3/stream.mp3', 'desc' => 'Köln/Berlin · Wissen & Musik' ),
	);
}

add_action( 'rest_api_init', function () {
	register_rest_route( 'oneberlin-app/v1', '/stations',
 array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function () {
			$out = array();
			foreach ( get_posts( array( 'post_type' => 'obapp_station', 'post_status' => 'publish', 'posts_per_page' => 100, 'orderby' => 'menu_order title', 'order' => 'ASC' ) ) as $p ) {
				$u = (string) get_post_meta( $p->ID, '_obapp_stream', true );
				if ( 0 !== strpos( $u, 'https://' ) ) {
					continue;
				}
				$t = get_post_thumbnail_id( $p->ID );
				$out[] = array(
					'id'     => $p->ID,
					'name'   => html_entity_decode( get_the_title( $p ), ENT_QUOTES, 'UTF-8' ),
					'stream' => $u,
					'desc'   => (string) get_post_meta( $p->ID, '_obapp_desc', true ),
					'logo'   => $t ? (string) wp_get_attachment_image_url( $t, 'medium' ) : '',
				);
			}
			$have = array();
			foreach ( $out as $o ) {
				$have[] = $o['stream'];
			}
			foreach ( obapi_default_stations() as $i => $d ) {
				if ( ! in_array( $d['stream'], $have, true ) ) {
					$out[] = array( 'id' => 'std' . $i, 'name' => $d['name'], 'stream' => $d['stream'], 'desc' => $d['desc'], 'logo' => '' );
				}
			}
			$resp = new WP_REST_Response( $out, 200 );
			$resp->header( 'Cache-Control', 'public, max-age=60' );
			return $resp;
		},
	) );
} );

/* ---------- Streaming-Seite im Spotify-Aufbau (gleiches Layout wie die App) ---------- */
add_action( 'wp_head', function () {
	if ( ! is_page( 221332 ) ) {
		return;
	}
	echo '<style id="obapi-look">'
	. '.obs-app{--g:#D4AF37;--soft:#B9C6E3;background:#121212!important;border-radius:16px;padding:10px!important;color:#fff}'
	. '.obs-app .obs-top{display:flex!important;align-items:center;gap:16px;padding:6px 8px 12px!important}'
	. '.obs-app .obs-search{flex:1;max-width:520px;margin:0 auto}'
	. '.obs-app .obs-search input{background:#fff!important;color:#111!important;border-radius:999px!important;border:0!important;padding:11px 18px!important}'
	. '.obs-app .obs-premium-cta{background:#5B4BFF!important;color:#fff!important;border-radius:999px!important;font-weight:700;padding:9px 16px!important}'
	. '.obs-app .obs-tabs{display:flex!important;gap:8px;overflow-x:auto;padding:4px 8px 12px!important}'
	. '.obs-app .obs-tabs button{background:rgba(255,255,255,.09)!important;color:#fff!important;border:0!important;border-radius:999px!important;padding:8px 16px!important;font-size:14px!important;font-weight:600;white-space:nowrap}'
	. '.obs-app .obs-tabs button.is-on{background:#fff!important;color:#121212!important}'
	. '.obs-app .obs-view{background:#181818;border-radius:14px;padding:18px 18px 24px!important}'
	. '.obs-app .obs-sec-head h2,.obs-app .obs-sec-head h3{font-size:22px!important;font-weight:800!important;letter-spacing:-.2px}'
	. '.obs-app .obs-sec-head a{color:var(--soft)!important;font-size:13px;font-weight:700}'
	. '.obs-app .obs-card{background:rgba(255,255,255,.05)!important;border-radius:10px!important;padding:12px!important;transition:background .15s}'
	. '.obs-app .obs-card:hover{background:rgba(255,255,255,.13)!important}'
	. '.obs-app .obs-card img{border-radius:8px!important;box-shadow:0 8px 20px rgba(0,0,0,.35)}'
	. '.obs-app .obs-card strong{font-size:15px!important;font-weight:700}'
	. '.obs-app .obs-card-meta,.obs-app .obs-card small,.obs-app .obs-card span{color:var(--soft)}'
	. '.obs-app .obs-btn{background:var(--g)!important;color:#121212!important;border:0!important;border-radius:999px!important;font-weight:800}'
	. '@media(min-width:900px){'
	. '.obs-app{display:grid!important;grid-template-columns:240px minmax(0,1fr);grid-template-areas:"side top" "side main" "side live";gap:10px 12px;align-items:start}'
	. '.obs-app .obs-top{grid-area:top}'
	. '.obs-app .obs-tabs{grid-area:side;flex-direction:column!important;overflow:visible;position:sticky;top:90px;background:#181818;border-radius:14px;padding:12px!important;gap:2px}'
	. '.obs-app .obs-tabs button{background:transparent!important;color:var(--soft)!important;border-radius:8px!important;text-align:left;padding:11px 14px!important;font-size:15px!important}'
	. '.obs-app .obs-tabs button:hover{color:#fff!important}'
	. '.obs-app .obs-tabs button.is-on{background:rgba(255,255,255,.12)!important;color:#fff!important}'
	. '.obs-app .obs-genres{grid-area:side;display:none}'
	. '.obs-app .obs-view{grid-area:main}'
	. '.obs-app .obs-radio-live{grid-area:live}'
	. '.obs-app .obs-grid.obs-row{grid-template-columns:repeat(auto-fill,minmax(170px,1fr))!important}'
	. '}'
	. '</style>';
}, 99 );

add_action( 'rest_api_init', function () {
	register_rest_route( 'oneberlin-app/v1', '/audiobooks', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$uid    = obapi_auth( $r );
			$books  = array();
			$source = 'fallback';
			// Alle dürfen hören (mit Werbung): Katalog mit den Rechten des Inhabers abrufen
			$adm = get_users( array( 'role' => 'administrator', 'number' => 1, 'fields' => 'ID', 'orderby' => 'ID' ) );
			$cid = $adm ? (int) $adm[0] : (int) $uid;
			if ( $cid ) {
				wp_set_current_user( $cid );
				$res = rest_do_request( new WP_REST_Request( 'GET', '/onestream/v1/catalog' ) );
				$d   = $res->get_data();
				wp_set_current_user( 0 );
				if ( 200 === $res->get_status() && is_array( $d ) && isset( $d['items']['audiobook'] ) ) {
					$source = 'catalog';
					foreach ( (array) $d['items']['audiobook'] as $b ) {
						$ch = array();
						foreach ( (array) ( $b['chapters'] ?? array() ) as $c ) {
							$src = (string) ( $c['src'] ?? '' );
							if ( 0 === strpos( $src, '/' ) ) {
								$src = home_url( $src );
							}
							$ch[] = array( 'title' => (string) ( $c['title'] ?? '' ), 'src' => 0 === strpos( $src, 'https://' ) ? $src : '' );
						}
						$books[] = array(
							'id'       => (int) ( $b['id'] ?? 0 ),
							'title'    => (string) ( $b['title'] ?? '' ),
							'artist'   => (string) ( $b['artist'] ?? '' ),
							'cover'    => (string) ( $b['cover'] ?? '' ),
							'text'     => wp_strip_all_tags( (string) ( $b['text'] ?? '' ) ),
							'locked'   => false,
							'chapters' => $ch,
						);
					}
				}
			}
			if ( ! $books ) {
				foreach ( get_posts( array( 'post_type' => 'obs_audiobook', 'post_status' => 'publish', 'posts_per_page' => 50 ) ) as $p ) {
					$t = get_post_thumbnail_id( $p->ID );
					$books[] = array(
						'id'       => $p->ID,
						'title'    => html_entity_decode( get_the_title( $p ), ENT_QUOTES, 'UTF-8' ),
						'artist'   => 'OneBerlin Records',
						'cover'    => $t ? (string) wp_get_attachment_image_url( $t, 'large' ) : '',
						'text'     => wp_strip_all_tags( get_the_excerpt( $p ) ),
						'locked'   => true,
						'chapters' => array(),
					);
				}
			}
			$resp = new WP_REST_Response( array( 'source' => $source, 'books' => $books ), 200 );
			$resp->header( 'Cache-Control', 'no-store' );
			return $resp;
		},
	) );
} );

function obapi_secret() {
	return wp_salt( 'auth' ) . 'obapi';
}

function obapi_make_token( $uid ) {
	$exp = time() + 90 * DAY_IN_SECONDS;
	$sig = hash_hmac( 'sha256', $uid . '.' . $exp, obapi_secret() );
	return rtrim( strtr( base64_encode( $uid . '.' . $exp . '.' . $sig ), '+/', '-_' ), '=' );
}

function obapi_auth( WP_REST_Request $r ) {
	$h = $r->get_header( 'authorization' );
	if ( ! $h || ! preg_match( '/^Bearer\s+(\S+)$/i', $h, $m ) ) {
		return is_user_logged_in() ? get_current_user_id() : 0;
	}
	$raw = base64_decode( strtr( $m[1], '-_', '+/' ) );
	$p   = $raw ? explode( '.', $raw ) : array();
	if ( 3 !== count( $p ) || (int) $p[1] < time() ) {
		return 0;
	}
	return hash_equals( hash_hmac( 'sha256', $p[0] . '.' . $p[1], obapi_secret() ), $p[2] ) ? (int) $p[0] : 0;
}

/** Hörer-Stufe: premium oder free. Sucht in den Konto-Daten nach einer Premium-Kennzeichnung. */
function obapi_plan( $uid ) {
	foreach ( get_user_meta( $uid ) as $k => $v ) {
		if ( preg_match( '/(plan|premium|abo|tier|stufe)/i', $k ) && isset( $v[0] ) && preg_match( '/premium/i', (string) $v[0] ) ) {
			return 'premium';
		}
	}
	return 'free';
}

/* ===== Web-Player: die Streamingseite /stream/ (Shortcode [oneberlin_player]) ===== */
const OBAPI_SEITE = 221332;

/** /stream/ ist eine eigene Vollbildseite. Impressum, Datenschutz und der Weg zurück zur Hauptseite stehen im Player. */
add_filter( 'template_include', function ( $t ) {
	return is_page( OBAPI_SEITE ) ? __DIR__ . '/seite.php' : $t;
}, 9999 );
add_filter( 'show_admin_bar', function ( $an ) {
	return is_page( OBAPI_SEITE ) ? false : $an;
} );
add_action( 'wp_head', function () {
	echo '<style id="obp-nobar">.oneradio-bar{display:none!important}body{padding-bottom:0!important}header.wp-block-template-part{position:static!important}</style>';
}, 99 );

/** Name und Beschreibung für Browser, Suchmaschinen und geteilte Links. */
const OBAPI_TEXT = 'OneBerlinMusic von OneBerlinMedia (früher Klangblick): OneBerlinRadio live, Musik und Hörbücher streamen. Kostenlos und ohne Konto.';
add_filter( 'document_title_parts', function ( $p ) {
	if ( is_page( OBAPI_SEITE ) ) {
		$p['title'] = 'OneBerlinMusic';
	}
	return $p;
} );
add_filter( 'jetpack_seo_meta_tags', function ( $m ) {
	if ( is_page( OBAPI_SEITE ) ) {
		$m['description'] = OBAPI_TEXT;
	}
	return $m;
}, 99 );
add_filter( 'jetpack_open_graph_tags', function ( $m ) {
	if ( is_page( OBAPI_SEITE ) ) {
		$m['og:title'] = $m['twitter:text:title'] = 'OneBerlinMusic';
		$m['og:description'] = OBAPI_TEXT;
	}
	return $m;
}, 99 );

/** Dateien des Web-Players nur auf der OneBerlinMusic-Seite laden. */
add_action( 'wp_enqueue_scripts', function () {
	if ( is_page( OBAPI_SEITE ) ) {
		wp_enqueue_style( 'oneberlinmusic', plugins_url( 'assets/player.css', __FILE__ ), array(), OBAPI_VERSION );
		wp_enqueue_script( 'oneberlinmusic', plugins_url( 'assets/player.js', __FILE__ ), array(), OBAPI_VERSION, true );
	}
}, 99 );

add_shortcode( 'oneberlin_player', function () {
	$assets = plugins_url( 'assets/', __FILE__ );
	$konto  = home_url( '/mein-konto/' );
	$cfg    = array(
		'api'       => esc_url_raw( rest_url( 'oneberlin-app/v1/' ) ),
		'catalog'   => esc_url_raw( rest_url( 'onestream/v1/catalog' ) ),
		'schedule'  => esc_url_raw( rest_url( 'oneradio/v1/schedule' ) ),
		'assets'    => $assets,
		'app'       => home_url( '/app-store/#klangblick' ),
		'radioLogo' => 'https://oneberlinmedia.de/wp-content/uploads/2026/12/OneBerlin-Radio-Bildmarke-sauber.png',
		// Original-Logos wie in der App, 1 = dunkler Hintergrund
		'logos'     => array(
			'radioeins'              => array( 's_radioeins.png', 0 ),
			'rbb 88.8'               => array( 's_rbb888.png', 0 ),
			'rbb24 Inforadio'        => array( 's_inforadio.png', 0 ),
			'Fritz'                  => array( 's_fritz.png', 0 ),
			'98.8 KISS FM'           => array( 's_kissfm.png', 0 ),
			'JAM FM'                 => array( 's_jamfm.png', 0 ),
			'104.6 RTL'              => array( 's_rtl.png', 1 ),
			'FluxFM'                 => array( 's_fluxfm.png', 1 ),
			'Deutschlandfunk Kultur' => array( 's_dlfkultur.png', 0 ),
			'Deutschlandfunk Nova'   => array( 's_dlfnova.png', 0 ),
		),
	);
	$vote = do_shortcode( '[oneberlin_hoererwahl target="radio"]' ) . do_shortcode( '[oneberlin_hoererwahl target="stream"]' );
	$zeichen = str_replace( array( "\r", "\n" ), '', (string) file_get_contents( __DIR__ . '/assets/zeichen.svg' ) );
	$ic = function ( $n ) {
		static $p = array(
			'home' => 'M10 19v-5h4v5c0 .55.45 1 1 1h3c.55 0 1-.45 1-1v-7h1.7c.46 0 .68-.57.33-.87L12.67 3.6c-.38-.34-.96-.34-1.34 0l-8.36 7.53c-.34.3-.13.87.33.87H5v7c0 .55.45 1 1 1h3c.55 0 1-.45 1-1z',
			'search' => 'M15.5 14h-.79l-.28-.27a6.5 6.5 0 0 0 1.48-5.34c-.47-2.78-2.79-5-5.59-5.34a6.505 6.505 0 0 0-7.27 7.27c.34 2.8 2.56 5.12 5.34 5.59a6.5 6.5 0 0 0 5.34-1.48l.27.28v.79l4.25 4.25c.41.41 1.08.41 1.49 0 .41-.41.41-1.08 0-1.49L15.5 14zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z',
			'radio' => 'M3.24 6.15C2.51 6.43 2 7.17 2 8v12c0 1.1.9 2 2 2h16a2 2 0 0 0 2-2V8c0-1.1-.9-2-2-2H8.3l7.43-3c.46-.19.68-.71.49-1.17a.894.894 0 0 0-1.17-.49L3.24 6.15zM7 20c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zm13-8h-2v-1c0-.55-.45-1-1-1s-1 .45-1 1v1H4V9c0-.55.45-1 1-1h14c.55 0 1 .45 1 1v3z',
			'person' => 'M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v1c0 .55.45 1 1 1h14c.55 0 1-.45 1-1v-1c0-2.66-5.33-4-8-4z',
			'close' => 'M18.3 5.71a.996.996 0 0 0-1.41 0L12 10.59 7.11 5.7A.996.996 0 1 0 5.7 7.11L10.59 12 5.7 16.89a.996.996 0 1 0 1.41 1.41L12 13.41l4.89 4.89a.996.996 0 1 0 1.41-1.41L13.41 12l4.89-4.89c.38-.38.38-1.02 0-1.4z',
			'expand' => 'M15.88 9.29 12 13.17 8.12 9.29a.996.996 0 1 0-1.41 1.41l4.59 4.59c.39.39 1.02.39 1.41 0l4.59-4.59a.996.996 0 0 0 0-1.41c-.39-.38-1.03-.39-1.42 0z',
			'shuffle' => 'M10.59 9.17 6.12 4.7a.996.996 0 1 0-1.41 1.41l4.46 4.46 1.42-1.4zm4.76-4.32 1.19 1.19L4.7 17.88a.996.996 0 1 0 1.41 1.41L17.96 7.46l1.19 1.19a.5.5 0 0 0 .85-.36V4.5c0-.28-.22-.5-.5-.5h-3.79a.5.5 0 0 0-.36.85zm-.52 8.56-1.41 1.41 3.13 3.13-1.2 1.2a.5.5 0 0 0 .36.85h3.79c.28 0 .5-.22.5-.5v-3.79c0-.45-.54-.67-.85-.35l-1.19 1.19-3.13-3.14z',
			'prev' => 'M7 6c.55 0 1 .45 1 1v10c0 .55-.45 1-1 1s-1-.45-1-1V7c0-.55.45-1 1-1zm3.66 6.82 5.77 4.07c.66.47 1.58-.01 1.58-.82V7.93c0-.81-.91-1.28-1.58-.82l-5.77 4.07a1 1 0 0 0 0 1.64z',
			'next' => 'm7.58 16.89 5.77-4.07c.56-.4.56-1.24 0-1.63L7.58 7.11C6.91 6.65 6 7.12 6 7.93v8.14c0 .81.91 1.28 1.58.82zM16 7v10c0 .55.45 1 1 1s1-.45 1-1V7c0-.55-.45-1-1-1s-1 .45-1 1z',
			'vote' => 'M19 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2zM10.6 16.2a1 1 0 0 1-1.4 0l-3-3a1 1 0 0 1 1.4-1.4l2.3 2.3 6.5-6.5A1 1 0 0 1 17.8 9z',
		);
		return '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="' . $p[ $n ] . '"/></svg>';
	};
	$tabs = '';
	foreach ( array( 'home' => 'Start', 'search' => 'Suche', 'radio' => 'Radio', 'vote' => 'Mitbestimmen' ) as $k => $n ) {
		$tabs .= '<button type="button" data-tab="' . $k . '"><i>' . $ic( $k ) . '</i>' . $n . '</button>';
	}
	$tabs .= '<a href="' . esc_url( $konto ) . '"><i>' . $ic( 'person' ) . '</i>Konto</a>';
	$marke = '<span class="wm">OneBerlin<em>Music</em></span>';
	$recht = '<a href="' . esc_url( home_url( '/' ) ) . '">oneberlinmedia.de</a><a href="' . esc_url( home_url( '/impressum/' ) ) . '">Impressum</a><a href="' . esc_url( home_url( '/datenschutzerklaerung/' ) ) . '">Datenschutz</a>';
	$keys = '<button type="button" class="ib s mu" data-do="shuffle" aria-label="Zufällige Reihenfolge">' . $ic( 'shuffle' ) . '</button><button type="button" class="ib mu" data-do="prev" aria-label="Vorheriger Titel">' . $ic( 'prev' ) . '</button><button type="button" class="pp" data-do="toggle" aria-label="Pause"></button><button type="button" class="ib mu" data-do="next" aria-label="Nächster Titel">' . $ic( 'next' ) . '</button><button type="button" class="ib s mu" data-do="repeat" aria-label="Wiederholen aus"></button>';
	$seek = '<span data-r="pos">0:00</span><input class="sk" type="range" min="0" max="1000" value="0" aria-label="Stelle im Titel"><span data-r="dur"></span>';
	ob_start();
	?>
<div id="kb" data-cfg="<?php echo esc_attr( wp_json_encode( $cfg ) ); ?>">
<aside class="side"><h1><button type="button" data-tab="home" class="brand" aria-label="OneBerlinMusic, Start"><?php echo $zeichen . $marke; // phpcs:ignore ?></button></h1><nav class="nav" aria-label="OneBerlinMusic"><?php echo $tabs; // phpcs:ignore ?></nav><div class="legal"><?php echo $recht; // phpcs:ignore ?></div></aside>
<div class="body"><div class="top"><button type="button" class="brand" data-tab="home" aria-label="OneBerlinMusic, Start"><?php echo str_replace( 'obz', 'obz2', $zeichen ) . $marke; // phpcs:ignore ?></button><button type="button" class="find" data-tab="search"><?php echo $ic( 'search' ); // phpcs:ignore ?><span>Titel, Album oder Künstler suchen</span></button></div>
<main class="main"><p class="para">Musik wird geladen …</p><noscript><p class="para">Zum Hören muss JavaScript eingeschaltet sein.</p></noscript></main>
<footer class="legal"><?php echo $recht; // phpcs:ignore ?></footer></div>
<div class="dock"><div class="mini" hidden><button type="button" class="op" data-do="open" aria-label="Player öffnen"><span data-r="pic"></span><span class="tx"><b data-r="title"></b><span data-r="sub"></span></span></button><div class="ctl"><div class="keys"><?php echo $keys; // phpcs:ignore ?></div><div class="tm mu"><?php echo $seek; // phpcs:ignore ?></div></div><button type="button" class="ib x" data-do="stop" aria-label="Wiedergabe beenden"><?php echo $ic( 'close' ); // phpcs:ignore ?></button><span class="ln"></span></div><nav class="tabs" aria-label="OneBerlinMusic"><?php echo $tabs; // phpcs:ignore ?></nav></div>
<div class="full" role="dialog" aria-modal="true" aria-label="Player" hidden><div class="bar"><button type="button" class="ib" data-do="close" aria-label="Player schließen"><?php echo $ic( 'expand' ); // phpcs:ignore ?></button><p></p><span class="ib"></span></div><div class="pic"></div><h2></h2><p class="ar"></p><p class="st" role="status"></p><span class="pill">Live</span><div class="tm mu"><?php echo $seek; // phpcs:ignore ?></div><div class="keys"><?php echo $keys; // phpcs:ignore ?></div><p class="nx"></p></div>
<div class="votebox" hidden><div class="vote"><p>Sag uns, welche Genres bei OneBerlinRadio und im Streaming im Mittelpunkt stehen sollen. Jede Woche zählt neu.</p><?php echo $vote; // phpcs:ignore ?></div></div>
</div>
	<?php
	// Ohne Zeilenumbrüche, damit WordPress keine Absätze hineinsetzt
	return str_replace( array( "\r", "\n" ), '', ob_get_clean() );
} );
